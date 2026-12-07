package com.example.trabalhocalculo3.mathMotor.density;

public class ConstantDensity implements DensityFunction {
    private final double rho;
    // Cria uma densidade constante com valor rho.
    public ConstantDensity(double rho) { this.rho = rho; }
    // Retorna a mesma densidade para qualquer ponto (x, y, z).
    @Override public double evaluate(double x, double y, double z) { return rho; }
}