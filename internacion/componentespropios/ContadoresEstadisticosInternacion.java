package internacion.componentespropios;

import des.ContadoresEstadisticos;
import internacion.estadodelsistema.Codigos;

public class ContadoresEstadisticosInternacion extends ContadoresEstadisticos {

    private static final int S = Codigos.CANTIDAD_SECTORES;

    //Salidas del MC
    private int[] internados;
    private int derivados;
    private int ingresosACola;
    private double sumaEsperas;
    private int esperasFinalizadas;
    private int internadosDirectos;
    private int llegadas;
    private double[] areaOcupadas;
    private double areaCola;

    private double tUltimo;

    @Override
    public void inicializar() {
        internados = new int[S];
        derivados = 0;
        ingresosACola = 0;
        sumaEsperas = 0.0;
        esperasFinalizadas = 0;
        internadosDirectos = 0;
        llegadas = 0;
        areaOcupadas = new double[S];
        areaCola = 0.0;
        tUltimo = 0.0;
    }

    private boolean enVentana(double t) {
        return t >= Parametros.CALENTAMIENTO_DIAS && t < Parametros.HORIZONTE_DIAS;
    }

    public void actualizarAreas(double t, int[] ocupadas, int largoCola) {
        double a = Math.max(tUltimo, Parametros.CALENTAMIENTO_DIAS);
        double b = Math.min(t, Parametros.HORIZONTE_DIAS);
        if (b > a) {
            double dt = b - a;
            for (int s = 0; s < S; s++) {
                areaOcupadas[s] += ocupadas[s] * dt;
            }
            areaCola += largoCola * dt;
        }
        tUltimo = t;
    }

    public int alcanzoHorizonte() {
        return tUltimo >= Parametros.HORIZONTE_DIAS ? 1 : 0;
    }

    public void registrarLlegada(double t) {
        if (enVentana(t)) {
            llegadas++;
        }
    }

    public void registrarInternacion(double t, int sector, boolean directo) {
        if (enVentana(t)) {
            internados[sector - 1]++;
            if (directo) {
                internadosDirectos++;
            }
        }
    }

    public void registrarDerivacion(double t) {
        if (enVentana(t)) {
            derivados++;
        }
    }

    public void registrarIngresoACola(double t) {
        if (enVentana(t)) {
            ingresosACola++;
        }
    }

    public void registrarFinEspera(double t, double espera) {
        if (enVentana(t)) {
            sumaEsperas += espera;
            esperasFinalizadas++;
        }
    }

    //Getters
    public int[] getInternados() {
        return internados.clone();
    }

    public int getDerivados() {
        return derivados;
    }

    public int getIngresosACola() {
        return ingresosACola;
    }

    public double getSumaEsperas() {
        return sumaEsperas;
    }

    public int getEsperasFinalizadas() {
        return esperasFinalizadas;
    }

    public int getInternadosDirectos() {
        return internadosDirectos;
    }

    public int getLlegadas() {
        return llegadas;
    }

    public double[] getAreaOcupadas() {
        return areaOcupadas.clone();
    }

    public double getAreaCola() {
        return areaCola;
    }
}
