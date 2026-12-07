package com.example.trabalhocalculo3.graphics;

import com.example.trabalhocalculo3.mathMotor.density.DensityFunction;

public final class DensityColorMap {
    // Construtor privado: classe utilitária, não deve ser instanciada.
    private DensityColorMap() {}

    // Gera as cores do mapa de densidade: avalia ρ em cada vértice, normaliza entre o mínimo e o máximo
    // e converte em um degradê azul → verde → vermelho. Retorna um RGB por vértice, no mesmo layout de Mesh3D.getPositions().
    public static float[] build(float[] p, DensityFunction rho) {
        int n = p.length / 3;
        double[] val = new double[n];
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (int v = 0; v < n; v++) {
            val[v] = rho.evaluate(p[3*v], p[3*v + 1], p[3*v + 2]);
            min = Math.min(min, val[v]);
            max = Math.max(max, val[v]);
        }
        float[] colors = new float[n * 3];
        double range = max - min;
        for (int v = 0; v < n; v++) {
            float t = range > 1e-12 ? (float) ((val[v] - min) / range) : 0.5f;
            colors[3*v]     = t > 0.5f ? (t - 0.5f) * 2f : 0f;   // R
            colors[3*v + 1] = 1f - Math.abs(t - 0.5f) * 2f;      // G
            colors[3*v + 2] = t < 0.5f ? (0.5f - t) * 2f : 0f;   // B
        }
        return colors;
    }
}