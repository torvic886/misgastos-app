package com.misgastos.service;

import java.util.Arrays;

/**
 * Cálculos estadísticos del módulo de inteligencia de negocios, sin librerías externas (DEC-052,
 * opción A del propietario): Pearson, Spearman con empates, valor p de la correlación con la
 * distribución t de Student, mediana, desviación robusta (MAD) y recta de mínimos cuadrados.
 * Sin pantalla ni base, para probarlo contra valores de referencia publicados.
 */
public final class EstadisticaBi {

    /** Con menos datos no se calcula una correlación. */
    public static final int MINIMO_CORRELACION = 10;
    /** Por debajo de este número la correlación se muestra con aviso de muestra pequeña. */
    public static final int AVISO_MUESTRA_PEQUENA = 30;
    /** Factor que vuelve la MAD comparable con la desviación típica en datos normales. */
    public static final double FACTOR_MAD = 1.4826;

    private EstadisticaBi() {
    }

    /** Coeficiente de Pearson; NaN si alguna variable no varía o hay menos de 2 pares. */
    public static double pearson(double[] x, double[] y) {
        if (x.length != y.length) {
            throw new IllegalArgumentException("Las dos variables deben tener el mismo número de datos");
        }
        int n = x.length;
        if (n < 2) {
            return Double.NaN;
        }
        double mx = promedio(x);
        double my = promedio(y);
        double sxy = 0;
        double sxx = 0;
        double syy = 0;
        for (int i = 0; i < n; i++) {
            double dx = x[i] - mx;
            double dy = y[i] - my;
            sxy += dx * dy;
            sxx += dx * dx;
            syy += dy * dy;
        }
        if (sxx == 0 || syy == 0) {
            return Double.NaN;
        }
        double r = sxy / Math.sqrt(sxx * syy);
        return Math.max(-1, Math.min(1, r));
    }

    /** Coeficiente de Spearman: Pearson sobre los rangos, con rango promedio en los empates. */
    public static double spearman(double[] x, double[] y) {
        return pearson(rangos(x), rangos(y));
    }

    /** Rangos 1..n; los valores iguales reciben el promedio de sus posiciones. */
    public static double[] rangos(double[] v) {
        int n = v.length;
        Integer[] orden = new Integer[n];
        for (int i = 0; i < n; i++) {
            orden[i] = i;
        }
        Arrays.sort(orden, (a, b) -> Double.compare(v[a], v[b]));
        double[] r = new double[n];
        int i = 0;
        while (i < n) {
            int j = i;
            while (j + 1 < n && v[orden[j + 1]] == v[orden[i]]) {
                j++;
            }
            double rango = (i + j) / 2.0 + 1;
            for (int k = i; k <= j; k++) {
                r[orden[k]] = rango;
            }
            i = j + 1;
        }
        return r;
    }

    /**
     * Valor p de dos colas de la hipótesis «no hay correlación», con t = r·√((n−2)/(1−r²)) y n−2
     * grados de libertad. NaN si r es NaN o n &lt; 3.
     */
    public static double valorP(double r, int n) {
        if (Double.isNaN(r) || n < 3) {
            return Double.NaN;
        }
        if (Math.abs(r) >= 1) {
            return 0;
        }
        double gl = n - 2;
        double t = r * Math.sqrt(gl / (1 - r * r));
        return pDosColasT(t, gl);
    }

    /** P(|T| ≥ |t|) para la t de Student con gl grados de libertad. */
    public static double pDosColasT(double t, double gl) {
        double x = gl / (gl + t * t);
        return betaIncompletaRegularizada(x, gl / 2, 0.5);
    }

    /** I_x(a, b), función beta incompleta regularizada (fracción continua de Lentz). */
    public static double betaIncompletaRegularizada(double x, double a, double b) {
        if (x <= 0) {
            return 0;
        }
        if (x >= 1) {
            return 1;
        }
        double ln = lnGamma(a + b) - lnGamma(a) - lnGamma(b) + a * Math.log(x) + b * Math.log(1 - x);
        double frente = Math.exp(ln);
        if (x < (a + 1) / (a + b + 2)) {
            return frente * fraccionBeta(x, a, b) / a;
        }
        return 1 - frente * fraccionBeta(1 - x, b, a) / b;
    }

    private static double fraccionBeta(double x, double a, double b) {
        final double eps = 1e-15;
        final double diminuto = 1e-300;
        double qab = a + b;
        double qap = a + 1;
        double qam = a - 1;
        double c = 1;
        double d = 1 - qab * x / qap;
        if (Math.abs(d) < diminuto) {
            d = diminuto;
        }
        d = 1 / d;
        double h = d;
        for (int m = 1; m <= 300; m++) {
            int m2 = 2 * m;
            double aa = m * (b - m) * x / ((qam + m2) * (a + m2));
            d = 1 + aa * d;
            if (Math.abs(d) < diminuto) {
                d = diminuto;
            }
            c = 1 + aa / c;
            if (Math.abs(c) < diminuto) {
                c = diminuto;
            }
            d = 1 / d;
            h *= d * c;
            aa = -(a + m) * (qab + m) * x / ((a + m2) * (qap + m2));
            d = 1 + aa * d;
            if (Math.abs(d) < diminuto) {
                d = diminuto;
            }
            c = 1 + aa / c;
            if (Math.abs(c) < diminuto) {
                c = diminuto;
            }
            d = 1 / d;
            double del = d * c;
            h *= del;
            if (Math.abs(del - 1) < eps) {
                break;
            }
        }
        return h;
    }

    /** ln Γ(x) para x &gt; 0 (aproximación de Lanczos, g = 7). */
    public static double lnGamma(double x) {
        double[] c = { 0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
                -176.61502916214059, 12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6,
                1.5056327351493116e-7 };
        if (x < 0.5) {
            return Math.log(Math.PI / Math.abs(Math.sin(Math.PI * x))) - lnGamma(1 - x);
        }
        x -= 1;
        double s = c[0];
        for (int i = 1; i < 9; i++) {
            s += c[i] / (x + i);
        }
        double t = x + 7.5;
        return 0.5 * Math.log(2 * Math.PI) + (x + 0.5) * Math.log(t) - t + Math.log(s);
    }

    public static double promedio(double[] v) {
        double s = 0;
        for (double d : v) {
            s += d;
        }
        return v.length == 0 ? Double.NaN : s / v.length;
    }

    public static double mediana(double[] v) {
        if (v.length == 0) {
            return Double.NaN;
        }
        double[] o = v.clone();
        Arrays.sort(o);
        int n = o.length;
        return n % 2 == 1 ? o[n / 2] : (o[n / 2 - 1] + o[n / 2]) / 2;
    }

    /** Desviación robusta: mediana de |v − mediana| × 1,4826. */
    public static double desviacionRobusta(double[] v) {
        double m = mediana(v);
        double[] dif = new double[v.length];
        for (int i = 0; i < v.length; i++) {
            dif[i] = Math.abs(v[i] - m);
        }
        return mediana(dif) * FACTOR_MAD;
    }

    /** Recta y = a + b·x por mínimos cuadrados: {a, b}. NaN si x no varía. */
    public static double[] recta(double[] x, double[] y) {
        double mx = promedio(x);
        double my = promedio(y);
        double sxy = 0;
        double sxx = 0;
        for (int i = 0; i < x.length; i++) {
            sxy += (x[i] - mx) * (y[i] - my);
            sxx += (x[i] - mx) * (x[i] - mx);
        }
        if (sxx == 0) {
            return new double[] { Double.NaN, Double.NaN };
        }
        double b = sxy / sxx;
        return new double[] { my - b * mx, b };
    }

    /** «débil», «moderada» o «fuerte» según |r| (&lt; 0,3, &lt; 0,6, el resto). */
    public static String fuerza(double r) {
        double a = Math.abs(r);
        return a < 0.3 ? "débil" : a < 0.6 ? "moderada" : "fuerte";
    }
}
