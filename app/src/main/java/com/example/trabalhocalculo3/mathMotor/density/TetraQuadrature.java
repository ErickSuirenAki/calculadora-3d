package com.example.trabalhocalculo3.mathMotor.density;

// Regra de Keast (grau 3) em coordenadas baricêntricas (λO, λA, λB, λC).
// Pesos normalizados: ∭_T g dV ≈ V · Σ W[i] g(p_i)
final class TetraQuadrature {
    static final double A = 0.5, B = 1.0 / 6.0;
    static final double[][] BARY = {
            {0.25, 0.25, 0.25, 0.25},
            {A, B, B, B},
            {B, A, B, B},
            {B, B, A, B},
            {B, B, B, A}
    };
    static final double[] W = {-0.8, 0.45, 0.45, 0.45, 0.45};
    // Construtor privado: a classe só guarda constantes e não deve ser instanciada.
    private TetraQuadrature() {}
}