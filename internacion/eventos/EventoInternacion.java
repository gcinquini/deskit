package internacion.eventos;

import des.ContadoresEstadisticos;
import des.EstadoDelSistema;
import des.Evento;
import des.LibreriaDeRutinas;
import des.ListaDeEventos;
import internacion.componentespropios.ContadoresEstadisticosInternacion;
import internacion.componentespropios.LibreriaDeRutinasInternacion;
import internacion.componentespropios.Parametros;
import internacion.estadodelsistema.Codigos;
import internacion.estadodelsistema.Paciente;
import internacion.estadodelsistema.Sanatorio;
import internacion.estadodelsistema.Sector;

public abstract class EventoInternacion extends Evento {

    protected EventoInternacion(double saltoDeTiempo) {
        super(saltoDeTiempo);
    }

    @Override
    public final void rutinaDeEvento(EstadoDelSistema modelo, ContadoresEstadisticos contadores,
            ListaDeEventos eventos, LibreriaDeRutinas libreria) {
        Sanatorio m = (Sanatorio) modelo;
        ContadoresEstadisticosInternacion c = (ContadoresEstadisticosInternacion) contadores;
        LibreriaDeRutinasInternacion lib = (LibreriaDeRutinasInternacion) libreria;
        double t = getTiempoDeOcurrencia();

        c.actualizarAreas(t, m.ocupadasPorSector(), m.getCola().cantidadPacientes());

        ejecutar(m, c, eventos, lib, t);

        if (Parametros.TRAZA) {
            m.mostrarEstadoEntidades();
        }
    }

    protected abstract void ejecutar(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
            LibreriaDeRutinasInternacion lib, double t);

    protected static void ingresarEnCama(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
            double t, Paciente p, Sector s, boolean directo) {
        s.ingresar(p);
        p.setTiempoInicioInternacion(t);
        p.setLifecyclePhase(Codigos.FASE_INTERNADO);
        c.registrarInternacion(t, s.getCodigo(), directo);
        traza("El MODELO interna a " + p.descripcion() + " en " + s.getId()
                + (directo ? " (ingreso directo)" : " (desde la Cola SEMET)") + " por " + p.getDiasInternacion()
                + " días.");
        eventos.agregar(new EventoFinInternacion(p.getDiasInternacion(), p));
    }

    protected static void derivar(Sanatorio m, ContadoresEstadisticosInternacion c, double t, Paciente p, Sector s) {
        m.getHospital().recibir(p);
        p.setLifecyclePhase(Codigos.FASE_SALIENDO); // El Paciente sale del sistema
        c.registrarDerivacion(t);
        traza("El MODELO deriva a " + p.descripcion() + " al Hospital de Niños: " + s.getId()
                + " no tiene camas libres.");

    }

    protected static void finalizarIncorporacion(Sanatorio m, ContadoresEstadisticosInternacion c, double t,
            Paciente p) {

        p.setTiempoInicioEspera(t);
        p.setLifecyclePhase(Codigos.FASE_EN_ESPERA);
        m.getCola().incorporar(p);
        c.registrarIngresoACola(t);
        traza("El MODELO incorpora a " + p.descripcion() + " a la Cola SEMET: "
                + Codigos.nombreSector(p.getSectorRequerido()) + " no tiene camas libres.");

    }

    protected static void revisarCamas(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
            double t, Sector s) {
        while (true) {
            if (s.hayCamaLibre()) {
                if (!m.getCola().hayPacientesDelSector(s.getCodigo())) {
                    return;
                }
                finalizarRemocion(m, c, eventos, t, s);
            } else {
                if (!m.getCola().hayPacientesGravesDelSector(s.getCodigo())) {
                    return;
                }
                Paciente q = s.buscarTrasladable();
                if (q == null) {
                    return;
                }
                trasladar(q, s); // se libera una cama
            }
        }
    }

    protected static void trasladar(Paciente q, Sector s) {
        s.egresar(q);
        q.setTipoEgreso(Codigos.EGRESO_TRASLADO);
        q.setLifecyclePhase(Codigos.FASE_SALIENDO);
        traza("El MODELO traslada a " + q.descripcion() + " fuera de los sectores modelados y libera su cama en "
                + s.getId() + ".");

    }

    protected static void finalizarRemocion(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
            double t, Sector s) {

        Paciente p = m.getCola().removerPrioritario(s.getCodigo());
        if (p == null) {
            throw new IllegalStateException("Remoción sin pacientes de " + s.getId() + " en la cola");
        }
        p.setTiempoFinEspera(t);
        double espera = t - p.getTiempoInicioEspera();
        c.registrarFinEspera(t, espera);
        traza("El MODELO remueve de la Cola SEMET a " + p.descripcion() + " tras esperar " + espera + " días.");
        ingresarEnCama(m, c, eventos, t, p, s, false);

    }

    protected static void traza(String mensaje) {
        if (Parametros.TRAZA) {
            System.out.println("\t\t-- " + mensaje);
        }
    }
}
