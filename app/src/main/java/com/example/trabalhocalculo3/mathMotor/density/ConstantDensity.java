package com.example.trabalhocalculo3.mathMotor.density;

public class ConstantDensity implements DensityFunction {
    private final double rho;
    public ConstantDensity(double rho) { this.rho = rho; }
    @Override public double evaluate(double x, double y, double z) { return rho; }
}