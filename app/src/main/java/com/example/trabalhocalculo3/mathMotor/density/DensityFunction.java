package com.example.trabalhocalculo3.mathMotor.density;

// Campo escalar ρ: R³ → R (massa / unidade³ do modelo)
public interface DensityFunction {
    // Retorna a densidade no ponto (x, y, z).
    double evaluate(double x, double y, double z);
}