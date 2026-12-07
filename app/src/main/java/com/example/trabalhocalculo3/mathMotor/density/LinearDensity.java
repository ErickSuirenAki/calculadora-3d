package com.example.trabalhocalculo3.mathMotor.density;

// ρ(r) = ρ0 + ∇ρ · (r − r0) com gradiente constante
public class LinearDensity implements DensityFunction {
    private final double rho0, gx, gy, gz, x0, y0, z0;

    // Cria uma densidade linear que vale rho0 no ponto r0 e varia conforme o gradiente (gx, gy, gz).
    public LinearDensity(double rho0, double gx, double gy, double gz, double[] r0) {
        this.rho0 = rho0; this.gx = gx; this.gy = gy; this.gz = gz;
        this.x0 = r0[0]; this.y0 = r0[1]; this.z0 = r0[2];
    }

    // Retorna a densidade no ponto (x, y, z) pela fórmula linear.
    @Override
    public double evaluate(double x, double y, double z) {
        return rho0 + gx * (x - x0) + gy * (y - y0) + gz * (z - z0);
    }
}