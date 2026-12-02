# Fase 0 — Arquitectura, estructura, modelo de datos y objeciones

> Estado: propuesta para revisar. No hay código todavía.
> Fechas en UTC en la base; la UI muestra hora de Argentina (America/Argentina/Buenos_Aires, UTC-3).

---

## 1. Arquitectura

```
 Navegador / celular
 ┌──────────────────────┐
 │ Dashboard React      │
 │ (Vite + TS+Tailwind) │
 └──────────┬───────────┘
            │ HTTP (REST)  +  SSE (eventos en vivo)
 ┌──────────▼───────────┐        Docker Compose en tu compu (después, un VPS)
 │ web: nginx           │  sirve el frontend compilado y redirige /api → api
 └──────────┬───────────┘
 ┌──────────▼───────────┐
 │ api: FastAPI         │  login, lectura de datos, configuración,
 │ (NO tiene las keys   │  escribe COMANDOS (pausar, detener, iniciar sesión)
 │  del exchange)       │  y transmite EVENTOS por SSE
 └──────────┬───────────┘
            │ lee/escribe
 ┌──────────▼───────────┐
 │ SQLite (modo WAL)    │  única fuente de verdad: sesiones, órdenes, decisiones,
 │ + Parquet (velas)    │  auditoría, comandos, eventos, heartbeats
 └──────────▲───────────┘
            │ lee/escribe
 ┌──────────┴──────────────────────────────────────────────────────────────┐
 │ engine: worker de trading (proceso aparte; sigue aunque reinicies la API)│
 │                                                                          │
 │  Scheduler ──(al cierre de cada vela)──► Ciclo de cada sesión/carril:    │
 │    1 MarketData   velas 2 TF, spread, cartera                            │
 │    2 Quant        indicadores → régimen → señales candidatas (sin IA)    │
 │       └─ ¿hay algo que decidir? ── no ──► se registra HOLD y termina     │
 │    3 Agent        Claude: JSON validado (fase 2)                         │
 │    4 RiskManager  código puro: recorta / rechaza / dimensiona            │
 │    5 Executor     órdenes con clientOrderId (patrón outbox) + stops      │
 │    6 Registro     auditoría + eventos → SSE / Telegram                   │
 │                                                                          │
 │  Siempre corriendo: CommandProcessor (cada 1 s) · PositionMonitor        │
 │  (stops/objetivos en simulación, fills en demo/real) · Breakers          │
 │  (cortacorrientes) · Reconciler (al arrancar) · Heartbeat (watchdog)     │
 └──────────┬──────────────────────────────────────┬────────────────────────┘
            │ BrokerAdapter (interfaz común)       │ salidas externas
 ┌──────────┴─────────────┬──────────────────┐     ├─ Anthropic API (Claude)
 │ SimBroker (fase 1)     │ BinanceBroker    │     ├─ Fear & Greed / noticias (opcional)
 │ libro virtual, costos  │ demo/real (f. 5) │     ├─ dolarapi.com (cotización)
 │ y filtros reales       │ ccxt + OCO/OTOCO │     └─ Telegram (fase 5)
 └──────────┬─────────────┴────────┬─────────┘
            │ precios reales       │ órdenes reales/demo
            ▼ (API pública)        ▼
        Binance                 Binance (Demo Mode / cuenta real)
        (IOL / CEDEARs: otro adaptador en fase 6)
```

### Decisiones técnicas importantes (y por qué)

| # | Decisión | Por qué |
|---|---|---|
| D1 | **engine y api son procesos separados que se hablan solo por la base** (tabla `commands` de ida, tabla `events` de vuelta). | Reiniciar el dashboard no frena el trading. Un "Pausar" queda guardado aunque el motor esté reiniciando: se ejecuta apenas vuelve. Todo queda auditado. Evita sumar Redis/RabbitMQ. Latencia ≈ 1 s, suficiente para un botón de pánico. Con Postgres después se puede usar `LISTEN/NOTIFY`. |
| D2 | **Solo el engine tiene las keys de Binance.** | Un único "dueño" del exchange evita carreras (dos procesos mandando órdenes a la vez) y achica la superficie de ataque: si alguien entra al dashboard, no obtiene las keys. |
| D3 | **Mismo código para backtest, simulación, demo y real.** Solo cambian el `Broker` y el `Clock`. | La causa número uno de "en el backtest ganaba y en vivo no" es que son dos programas distintos. Acá estrategia, Risk Manager y ejecutor son literalmente los mismos. |
| D4 | **Cada sesión tiene su propio libro contable virtual** (`ledger_entries`). | Garantiza el tope de capital (regla 4) aunque la cuenta tenga más saldo, permite la carrera de modos (cada carril con su libro) y hace que "Detener y vender todo" venda **solo lo que compró el bot**, nunca lo que vos ya tenías en la cuenta. |
| D5 | **Plata y cantidades en `Decimal`; en SQLite se guardan como TEXT** (tipo propio de SQLAlchemy). | SQLAlchemy `Numeric` en SQLite pasa por `float` y pierde precisión. Guardar el texto exacto es seguro y en Postgres se mapea a `NUMERIC(38,18)`. Los indicadores (pandas) sí usan float: son señales, no plata. La conversión a `Decimal`, redondeada al `tickSize`/`stepSize` del exchange, ocurre en el Risk Manager. |
| D6 | **Indicadores escritos por nosotros en pandas** (sin TA-Lib ni pandas-ta). | Son pocos (EMA, RSI, MACD, ATR, Bollinger, volumen relativo), se testean contra valores conocidos, no dependen de librerías C ni de paquetes poco mantenidos, y vas a entender cada línea. |
| D7 | **Los ciclos corren al cierre de la vela** (ej. 14:00:05 UTC para velas de 1 h), no "cada 60 min desde que arrancó". | Decidir con velas cerradas evita señales que aparecen y desaparecen ("repainting") y hace que backtest y vivo vean exactamente los mismos datos. |
| D8 | **Patrón outbox para órdenes**: primero se guarda la intención con un `clientOrderId` determinístico (ej. `dk-<sesión>-<decisión>-E`), después se envía. | Si el proceso muere entre "mandé la orden" y "guardé que la mandé", al reiniciar se consulta a Binance por ese `clientOrderId` y no se duplica (regla 8). |
| D9 | **SSE** (Server-Sent Events) para tiempo real, no WebSocket. | El flujo en vivo es solo servidor → navegador; los comandos van por REST. SSE es HTTP común, se reconecta solo y pasa sin problemas por nginx. |
| D10 | **Velas en archivos Parquet**, no en SQLite. | Un backtest de 2 años de 20 activos en 15 min son ~1,4 M de filas; Parquet + pandas lo lee en milisegundos. SQLite queda para estado y auditoría. |
| D11 | **Una sola consulta a Claude por ciclo y por carril**, con todos los candidatos juntos. | Una consulta por activo multiplicaría el costo. Ver objeción 1. |
| D12 | **Logs estructurados (structlog, JSON)** con un filtro que tacha cualquier cosa con forma de key/secret. | Regla 9: las keys nunca aparecen en logs, aunque un error imprima un objeto entero. |
| D13 | **Puertos publicados solo en `127.0.0.1`** y `restart: unless-stopped` en Docker. | Nadie de tu Wi-Fi ve el dashboard; si la compu se reinicia, Docker levanta el engine solo y este retoma desde la base. |
| D14 | **Tests con datos grabados** (velas y `exchangeInfo` reales guardados como fixtures) + tests de propiedades (Hypothesis) para el Risk Manager. | Los tests no dependen de internet ni de Binance y son reproducibles. Hypothesis prueba miles de entradas al azar buscando un caso donde, por ejemplo, se supere el capital asignado. |

### Cómo se protege la plata en cada capa

1. **Configuración**: el entorno arranca en `sim`. Para `real`: frase exacta "OPERAR CON DINERO REAL" + tope de capital > 0 + keys verificadas.
2. **Verificación de la key al arrancar (demo/real)**: Binance tiene un endpoint que informa los permisos de la key (`/sapi/v1/account/apiRestrictions`). Propongo que el engine **se niegue a operar** si la key tiene retiros habilitados, préstamos de margen o futuros, o no tiene restricción de IP. *(A verificar en fase 5.)*
3. **Risk Manager determinístico** (abajo) sobre cada orden.
4. **Cortacorrientes** evaluados en cada ciclo, en cada fill y en cada pasada del monitor.
5. **Stops en el exchange** (OCO / OTOCO) en demo y real.
6. **Reconciliación** con el exchange antes de operar, siempre.

### Risk Manager: orden de las validaciones para una COMPRA

1. Sesión activa, sin pausa, sin cortacorriente, entorno coherente.
2. Activo dentro del universo de la sesión; no es stablecoin, token apalancado ni par con poco volumen; el par está en estado `TRADING`.
3. Estrategia permitida en el modo.
4. Límite de operaciones del día y de posiciones simultáneas (el "efectivo", que puede estar reducido por capital chico).
5. Confianza ≥ umbral (propuesta: 60).
6. Stop: debe existir, estar por debajo de la entrada y a una distancia dentro de una banda razonable (ej. entre 1× y 4× ATR). Si falta o es absurdo, se usa el default del modo (k × ATR). Objetivo: relación ganancia/riesgo ≥ la del modo.
7. Tamaño = el mínimo entre: riesgo permitido ÷ distancia al stop; tamaño máximo por posición; lugar libre dentro de la exposición máxima; USDT libre del libro de la sesión (dejando reserva para comisiones); y la fracción que pidió la IA.
8. Redondeo hacia abajo al `stepSize`, precio al `tickSize`; chequeo de `minQty` y `minNotional`. **Si queda por debajo del mínimo del exchange, se rechaza**: nunca se agranda la orden para llegar al mínimo, porque eso rompería el riesgo por operación.
9. Chequeo final: capital usado ≤ capital asignado (tope absoluto), exposición ≤ máxima, y en demo/real, saldo libre real suficiente.

Las **ventas** siempre se permiten (reducen riesgo), incluso en pausa. Un **ajuste de stop** solo puede subirlo (achicar el riesgo), nunca bajarlo.

---

## 2. Estructura de carpetas

```
agente-trading/
├── docker-compose.yml
├── .env.example                 # plantilla sin valores reales
├── README.md                    # paso a paso en castellano
├── docs/
├── backend/
│   ├── pyproject.toml
│   ├── alembic.ini
│   ├── migrations/              # cambios de esquema versionados (Alembic)
│   ├── src/tradeagent/
│   │   ├── config.py            # Settings desde .env (pydantic-settings)
│   │   ├── logging.py           # logs estructurados + redacción de secretos
│   │   ├── core/                # Decimal/Money, enums, Clock, errores, zona horaria
│   │   ├── models/              # tablas SQLAlchemy + repositorios
│   │   ├── brokers/
│   │   │   ├── base.py          # BrokerAdapter (Protocol) + DTOs: Order, Fill, Balance, SymbolRules
│   │   │   ├── sim.py           # SimBroker: libro virtual, comisiones, slippage, filtros
│   │   │   ├── binance.py       # (fase 5) ccxt + OCO/OTOCO
│   │   │   └── iol.py           # (fase 6) InvertirOnline API v2
│   │   ├── market/              # velas (+ caché Parquet), ticker, libro de órdenes, universo top-N
│   │   ├── quant/
│   │   │   ├── indicators.py
│   │   │   ├── regime.py
│   │   │   └── strategies/      # trend.py, mean_reversion.py, breakout.py, dca.py
│   │   ├── agent/               # (fase 2) cliente Claude, prompts, schemas Pydantic, presupuesto
│   │   ├── risk/
│   │   │   ├── modes.py         # presets Tranquilo / Moderado / Arriesgado
│   │   │   ├── manager.py       # Risk Manager
│   │   │   └── breakers.py      # cortacorrientes
│   │   ├── engine/
│   │   │   ├── main.py          # entrypoint del worker
│   │   │   ├── scheduler.py     # ciclos alineados al cierre de vela
│   │   │   ├── cycle.py         # un ciclo completo
│   │   │   ├── executor.py      # órdenes, clientOrderId, outbox
│   │   │   ├── monitor.py       # stops/objetivos (sim) y fills (demo/real)
│   │   │   ├── reconciler.py    # sincronización al arrancar
│   │   │   └── commands.py      # pausar / detener / iniciar, desde la base
│   │   ├── analytics/           # (fase 3) métricas, referencias, veredicto
│   │   ├── backtest/            # (fase 4) motor histórico con el mismo pipeline
│   │   ├── notify/              # (fase 5) Telegram
│   │   └── api/
│   │       ├── main.py
│   │       ├── auth.py
│   │       ├── schemas.py
│   │       └── routes/          # sessions, portfolio, decisions, trades, config, health, stream
│   └── tests/
│       ├── unit/                # indicadores, estrategias, risk, sim
│       ├── scenarios/           # caída 20 %, exchange caído, JSON inválido, orden duplicada,
│       │                        # saldo insuficiente, capital < mínimo
│       └── fixtures/            # velas y exchangeInfo grabados
└── frontend/
    ├── package.json · vite.config.ts · tailwind
    └── src/
        ├── api/                 # cliente REST + SSE
        ├── components/          # MetricCard (con "?"), PanicButton, PositionCard, Semaforo…
        ├── pages/               # Panel, Mercado, Diario, Comparador, Historial,
        │                        # Laboratorio, Configuracion, Salud, Ayuda
        ├── lib/                 # formato de moneda (USD/ARS) y fechas (hora Argentina)
        └── theme/               # claro/oscuro
```

---

## 3. Modelo de datos

```
races 1──* sessions 1──* cycles 1──* signals
                │            └──0..1 ai_calls 1──* decisions 1──1 risk_checks
                │                                      └──* orders
                ├──* positions 1──* orders 1──* fills
                ├──* ledger_entries      (libro contable de la sesión)
                ├──* equity_snapshots    (curva de capital + referencias)
                ├──* events              (auditoría + feed en vivo)
                └──0..1 reports

Tablas sueltas: app_settings · mode_presets · commands · heartbeats
                symbol_rules · fx_rates · backtest_runs (fase 4)
```

Convenciones: `id` UUID (texto) salvo `events.id` y `commands.id` (autoincrementales, para "leer desde el último visto"); montos `Decimal` como TEXT; fechas UTC con zona.

### Configuración

| Tabla | Campos clave | Notas |
|---|---|---|
| `app_settings` | `key`, `value` (JSON), `updated_at` | entorno (`sim`/`demo`/`real`), `real_unlocked_at`, `real_capital_cap`, presupuesto diario de IA, modelos, fuente de cotización, preferencias de notificación, hash de la contraseña del dashboard (argon2). **Ningún secreto del exchange ni de Anthropic** (esos solo en `.env`). |
| `mode_presets` | `mode`, `params` (JSON), `updated_at` | valores editables de cada modo; "restaurar" vuelve a los del código. |

### Sesiones y contabilidad

| Tabla | Campos clave | Notas |
|---|---|---|
| `races` | `id`, `created_at`, `capital`, `status` | agrupa los carriles de una carrera de modos. |
| `sessions` | `id`, `race_id?`, `name`, `environment`, `broker`, `mode`, `mode_params_snapshot` (JSON), `uses_ai` (bool), `allocated_capital`, `quote_asset` (USDT), `universe` (JSON), `status` (`active`/`paused`/`stopped`/`finished`), `pause_reason`, `paused_until`, `stop_reason`, `started_at`, `ends_at?`, `exit_rules` (JSON: ganancia/pérdida objetivo %), `peak_equity`, `day_start_equity`, `no_new_positions_reason?` | `mode_params_snapshot` congela los parámetros al iniciar: si después editás un modo, no cambia una sesión en curso (y los resultados se pueden comparar). `universe` se congela al inicio por la misma razón. |
| `ledger_entries` | `id`, `session_id`, `ts`, `asset`, `delta`, `kind` (`allocation`/`buy`/`sell`/`fee`/`dust`/`adjust`), `fill_id?` | saldo de la sesión = suma de `delta` por activo. Nada se "pisa": todo es un asiento nuevo. |
| `positions` | `id`, `session_id`, `symbol`, `strategy`, `status`, `qty_open`, `avg_entry_price`, `stop_price`, `take_profit_price`, `trailing` (JSON), `opened_at`, `closed_at`, `realized_pnl`, `fees_paid`, `exit_reason` (`stop`/`take_profit`/`signal`/`panic`/`breaker`/`session_end`), `open_decision_id`, `protection_order_list_id?` | `protection_order_list_id` = id de la OCO en Binance. |
| `orders` | `id`, `session_id`, `position_id?`, `decision_id?`, `client_order_id` (único), `exchange_order_id?`, `order_list_id?`, `symbol`, `side`, `type`, `role` (`entry`/`exit`/`stop`/`take_profit`), `price?`, `stop_price?`, `qty`, `status` (`pending_submit`/`new`/`partially_filled`/`filled`/`canceled`/`rejected`/`expired`/`unknown`), `error?`, `raw_last` (JSON), timestamps | `pending_submit` es el outbox (D8). |
| `fills` | `id`, `order_id`, `exchange_trade_id` (único), `price`, `qty`, `quote_qty`, `fee`, `fee_asset`, `fee_in_quote`, `is_maker`, `ts` | |
| `equity_snapshots` | `session_id`, `ts`, `cash`, `positions_value`, `equity`, `exposure_pct`, `bench_btc_equity`, `bench_cash_equity`, `fees_cum`, `ai_cost_cum` | base de la curva de capital, drawdown, P/L diario y referencias. Se escribe en cada ciclo y cada 5 min. |

### Decisiones y auditoría (regla 11)

| Tabla | Campos clave | Notas |
|---|---|---|
| `cycles` | `id`, `session_id`, `scheduled_for`, `started_at`, `finished_at`, `status` (`ok`/`skipped`/`error`), `market_summary` (JSON compacto), `candidates_count`, `ai_called`, `error?` | "qué vio el bot". |
| `signals` | `id`, `cycle_id`, `symbol`, `strategy`, `strength`, `suggested_stop`, `suggested_tp`, `regime`, `features` (JSON con los indicadores) | candidatos de la capa cuantitativa. |
| `ai_calls` | `id`, `cycle_id?`, `purpose` (`decision`/`session_report`/`weekly_report`), `model`, `request_payload` (JSON exacto que se envió), `response_raw`, `parsed` (JSON), `valid`, `validation_error?`, `stop_reason`, `input_tokens`, `output_tokens`, `cache_read_tokens`, `cache_write_tokens`, `cost_usd`, `latency_ms`, `error?`, `created_at` | qué vio la IA y qué respondió, con su costo. |
| `decisions` | `id`, `cycle_id`, `session_id`, `ai_call_id?`, `source` (`ai`/`quant`/`fallback_hold`/`rule`), `symbol?`, `action` (`buy`/`sell`/`hold`/`adjust_stop`), `size_fraction`, `stop`, `take_profit`, `confidence`, `explanation_es`, `created_at` | `rule` = acciones automáticas (stop tocado, pánico, fin de sesión). |
| `risk_checks` | `id`, `decision_id`, `verdict` (`approved`/`resized`/`rejected`), `checks` (JSON: lista de `{regla, ok, detalle}`), `final_qty`, `final_notional`, `final_stop`, `final_tp`, `risk_amount`, `reason_es` | qué decidió el Risk Manager y por qué. |
| `events` | `id` (autoinc.), `ts`, `session_id?`, `level`, `type`, `message_es`, `payload` (JSON) | auditoría general, errores y feed del SSE y de Telegram. |
| `commands` | `id` (autoinc.), `created_at`, `source` (`dashboard`/`telegram`/`cli`), `type` (`pause`/`resume`/`stop_and_liquidate`/`start_session`/`reload_config`…), `session_id?`, `payload`, `status` (`pending`/`processing`/`done`/`failed`), `processed_at?`, `result?` | D1. |

### Sistema y datos de mercado

| Tabla | Campos clave | Notas |
|---|---|---|
| `heartbeats` | `component`, `last_beat`, `last_cycle_at`, `next_cycle_at`, `exchange_latency_ms`, `version` | watchdog y pantalla de Salud. |
| `symbol_rules` | `symbol`, `status`, `tick_size`, `step_size`, `min_qty`, `min_notional`, `order_types` (JSON), `fetched_at` | filtros reales de Binance, se usan también en simulación (regla 10). |
| `fx_rates` | `ts`, `source` (`cripto`/`mep`/`blue`/`oficial`/`manual`), `ars_per_usd` | para mostrar en pesos. |
| `reports` | `id`, `session_id?`, `race_id?`, `kind`, `metrics` (JSON), `ai_summary_es`, `created_at` | reporte de fin de sesión y semanal. |
| `backtest_runs` | `id`, `params`, `train_period`, `test_period`, `results` (JSON), `created_at` | fase 4. |

---

## 4. Simulación honesta: cómo modelo los costos

- **Comisión**: 0,1 % por lado (tarifa estándar de spot), configurable.
- **Comisión de compra en el activo base**: en Binance, si comprás BTC con USDT, la comisión se descuenta de los BTC que recibís (salvo que pagues con BNB). El simulador hace lo mismo; si no, al "vender todo" intentaría vender más de lo que tiene. Lo que queda por debajo del mínimo vendible se registra como *dust* (polvo).
- **Slippage**: órdenes de mercado recorren el libro de órdenes real (snapshot en vivo) + un margen extra; en backtest, puntos básicos fijos + spread estimado.
- **Órdenes límite**: se llenan solo si el precio **cruza** el límite (no si apenas lo toca).
- **Stops con hueco de precio**: si la vela abre por debajo del stop, se ejecuta al precio de apertura (peor), no al stop. Esto es clave para el test de caída del 20 %.
- **Filtros**: `tickSize`, `stepSize`, `minQty`, `minNotional` reales.
- **Monitor de stops en simulación**: cada ~20 s mira el máximo y mínimo de la vela de 1 min, así no se le escapan las mechas entre chequeos.

---

## 5. Puntos con los que no estoy de acuerdo (o que hay que ajustar)

### 1. El costo de la IA probablemente supere la ganancia con USD 20–100 (el más importante)

Estimación gruesa (se va a medir en vivo). Supuestos: ~4.000 tokens de entrada y ~1.000–2.000 de salida (incluye el "razonamiento" del modelo) por consulta, y que a Claude solo se lo consulta cuando hay algo que decidir.

| | Opus 5.5 (US$4 / US$20 por millón) | Sonnet 5.5 (US$2 / US$10) | Haiku 5.5 (US$0,10 / US$0,50) |
|---|---|---|---|
| Por consulta | ~US$ 0,03–0,06 | ~US$ 0,02–0,03 | ~US$ 0,001 |
| Tranquilo (1–3 consultas/día) | ~US$ 1–5 / mes | ~US$ 0,5–2,5 | < US$ 0,15 |
| Moderado (4–10/día) | ~US$ 4–17 / mes | ~US$ 2–9 | < US$ 0,5 |
| Arriesgado (20–40/día) | ~US$ 20–65 / mes | ~US$ 10–35 | ~US$ 1–2 |

Con USD 100, un mes muy bueno para un bot sería +2 % = USD 2. **El modo Moderado con Opus puede costar entre 2 y 8 veces eso.** La carrera de modos con IA multiplica el costo por tres.

Propuestas:
- **Gestionar posiciones con reglas, no con IA en cada ciclo.** El stop, el stop dinámico y el objetivo los maneja el código. A Claude se lo consulta por una posición abierta solo ante eventos relevantes (el precio se movió más de 1 ATR desde la última revisión, cambió el régimen, se acerca al objetivo) o cada N ciclos. Si no, con una posición abierta habría una consulta por ciclo.
- **Agregar a la carrera carriles "solo cuantitativo" (sin IA) de cada modo.** Cuestan US$ 0 en IA y responden la única pregunta que importa: *¿Claude agrega más de lo que cuesta?* Si el carril con IA no le gana al carril sin IA por más que su costo, conviene apagar la IA para decidir y dejarla solo para los reportes (con Haiku, centavos).
- **Presupuesto diario de IA bajo por defecto** (propuesta: US$ 0,30/día sumando todas las sesiones).
- Modelos en `.env`: `AI_MODEL_DECISION=claude-opus-5-5` (el más capaz a precio razonable) y `AI_MODEL_ROUTINE=claude-haiku-5-5`. La carrera puede comparar modelos además de modos. Fable 5.2 existe, pero cuesta el doble que Opus y acá no lo justifica.
- Detalle técnico: Opus 5.5 siempre "piensa" (no se puede apagar). El costo se controla con el parámetro `effort` (bajo/medio), y Claude devuelve JSON validado contra el schema Pydantic (structured outputs). Si el modelo se niega a responder, se toma como HOLD. El caché de prompts ayuda poco con ciclos de 1 h o 4 h, porque el caché estándar dura 5 minutos.

### 2. USD 20 no alcanza para que los modos operen como están definidos

En Binance la orden mínima es de ~5 USDT. Ejemplo, Tranquilo con USD 20: riesgo por operación 0,5 % = USD 0,10; con un stop al 3 % del precio, la posición tendría que ser de USD 3,33, por debajo del mínimo, así que **no puede operar**. No voy a agrandar la orden para llegar al mínimo (rompería la regla de riesgo): se rechaza y se avisa en pantalla.

Mínimos aproximados para que cada modo funcione: Tranquilo ~USD 50, Moderado ~USD 30–50, Arriesgado ~USD 30 (con menos posiciones simultáneas). **Para dinero real recomiendo empezar con USD 100**, no con 20. El asistente de "Nueva sesión" va a calcular y mostrar esto según el monto.

### 3. Las comisiones matan al modo Arriesgado en 15 minutos

Ida y vuelta cuesta ~0,2 % del monto. Con un stop de ~1 % (2,5 × ATR en velas de 15 min), las comisiones se comen ~20 % de lo que arriesgás en **cada** operación, ganes o pierdas. En Tranquilo (4 h, stop de ~4 %) son ~5 %. Lo dejo como lo pediste, pero esperá que Arriesgado sea el modo que más le cuesta ganarle a comprar y mantener. El comparador lo va a mostrar con números.

### 4. "Solo spot" = solo posiciones compradas (long)

No se puede apostar a la baja. En mercado bajista lo mejor que puede hacer el bot es quedarse en USDT. Por eso el comparador muestra las dos referencias: en una caída, ganarle a "comprar y mantener BTC" es fácil, y aun así podés estar perdiendo plata contra "no hacer nada".

### 5. DCA y stop loss obligatorio se contradicen

Un DCA clásico no usa stop; con un stop de 1,5 × ATR deja de ser DCA. Propuesta: en Tranquilo, el DCA compra en tramos **solo si la tendencia diaria es alcista** (precio > EMA 200 diaria), con un stop estructural amplio (debajo de la EMA 200 diaria o 3 × ATR diario) colocado en el exchange y contado dentro del riesgo por operación. Así cumple la regla 7. Ojo: un DCA bien hecho se parece mucho a "comprar y mantener", que es justamente la referencia.

### 6. La IA no debería proponer el tamaño en dólares

El tamaño lo calcula el Risk Manager por riesgo. Propongo que Claude devuelva una **fracción del tamaño permitido** (25 / 50 / 75 / 100 %) según su confianza, más el stop y el objetivo dentro de los rangos del modo. Más un umbral de confianza mínima (60) para abrir.

### 7. Stop-limit vs. stop de mercado

En una caída fuerte, un stop-limit puede quedar "saltado" (el precio pasa de largo y la orden límite no se llena), y te quedás con la posición. Propuesta: usar la variante de **stop de mercado** dentro de la OCO cuando el par lo permita (se verifica en `exchangeInfo`). Si no, stop-limit con un margen amplio. Para entradas, Binance tiene **OTOCO**: una orden de entrada que, al llenarse, coloca sola la OCO de stop + objetivo, sin esperar al bot. *(Detalle a confirmar en fase 5.)*

### 8. Demo Mode antes que Testnet

El Spot Testnet tiene precios y libros de órdenes artificiales, con poca liquidez: sirve para probar que la API funciona, no para medir resultados. Demo Mode usa datos de mercado reales. Propongo Demo Mode como entorno 2 y Testnet solo para tests de integración. *(A confirmar el soporte de ccxt en fase 5; si falta, se llama al endpoint directamente.)*

### 9. Unas semanas de simulación no prueban casi nada en Tranquilo

Con ≤ 2 operaciones por día (en la práctica, bastantes menos), en 4 semanas vas a tener 10–20 operaciones: la tasa de acierto con eso es ruido. La app va a mostrar la cantidad de operaciones al lado de cada métrica y una advertencia cuando sean menos de 30. El backtest de la capa cuantitativa (varios años) complementa esto.

### 10. Caída máxima de la sesión: ¿"detener" incluye vender?

Si al tocar el drawdown máximo el bot solo deja de operar pero mantiene las posiciones, la pérdida puede pasar el límite. **Por defecto voy a hacer "detener y vender todo"** al tocar la caída máxima, y "pausa 24 h manteniendo posiciones con sus stops" al tocar la pérdida diaria. Lo mismo al finalizar una sesión por tiempo: se vende todo para que el resultado sea medible. Todo configurable.

Definiciones que propongo: la pérdida diaria se mide contra el capital de las 00:00 hora Argentina (incluye lo no realizado); la caída máxima, desde el pico de capital de la sesión. Los cortacorrientes miran el capital de trading. El costo de IA tiene su propio tope y se resta en el resultado neto que ves.

### 11. Si tu compu se apaga, y la IP dinámica

Los stops en Binance te protegen de la caída, pero mientras la compu está apagada no se suben los stops dinámicos, no se toman decisiones y Telegram no responde. Además, la key restringida por IP (regla 9) se rompe si tu proveedor de internet te cambia la IP (pasa seguido con conexiones hogareñas). El bot falla de forma segura (no puede operar), pero se frena. Para correr semanas en real, conviene un VPS chico con IP fija (~US$ 4–6/mes, otro costo a restar del resultado). No hace falta para la simulación.

### 12. Detalles chicos

- **Universo top-N**: se calcula por volumen 24 h en USDT, excluyendo stablecoins, tokens apalancados, envueltos (WBTC) y pares con etiqueta de monitoreo, y **se congela al inicio de la sesión**.
- **Una sola sesión real a la vez por cuenta** (dos sesiones operando el mismo par en la misma cuenta se pisarían). La carrera de modos, solo en simulación.
- **No operes a mano los mismos activos en esa cuenta** mientras corre el bot, o usá una cuenta o subcuenta aparte si tenés acceso.
- **Permiso de la key**: en Binance, "Spot" y "Margin" vienen en una misma casilla ("Enable Spot & Margin Trading"). La key sola no impide margen: lo impide el código (solo usa endpoints de spot), además de no activar la cuenta de margen ni el permiso de préstamos. Lo detallo en el README de la fase 5.
- **Noticias**: los titulares son texto de terceros y pueden traer instrucciones escondidas ("prompt injection"). Van marcados como datos no confiables, y el Risk Manager hace que no puedan causar daño (universo cerrado, tamaños acotados). Apagadas por defecto.
- **Pesos**: por defecto, "dólar cripto" de dolarapi.com (es la cotización relevante para USDT), con opción MEP/blue/oficial/manual.
- **Botón de pánico con el engine caído**: el comando queda en cola y se ejecuta apenas vuelve el engine; la pantalla lo avisa, recuerda que los stops en Binance siguen activos y explica cómo cerrar a mano desde la app de Binance. En fase 5 agrego un script de emergencia que vende todo sin depender del dashboard.
- **Login desde la fase 1** (es barato y evita reacomodar todo después); HTTPS cuando se suba a un servidor.

---

## 6. Qué incluye la fase 1 (para que lo valides)

- Backend: config, base + migraciones, datos de mercado reales (API pública de Binance), filtros de símbolos, indicadores, régimen, las 4 estrategias, Risk Manager + cortacorrientes, SimBroker, ejecutor con outbox, monitor, scheduler, comandos, reconciliación (contra el simulador).
- Sesiones **solo cuantitativas** en simulación (la IA entra en fase 2). Para la fase 1, un botón "iniciar sesión de prueba" con valores por defecto; el asistente completo es de la fase 2.
- API + SSE + login.
- Panel principal básico: capital, P/L total y de hoy (USD y ARS), semáforo, posiciones, curva contra BTC y USDT, último evento/señal, botones "Pausar" y "Detener y vender todo".
- Tests del Risk Manager y del simulador con los 6 escenarios pedidos.
- Docker Compose + README.
