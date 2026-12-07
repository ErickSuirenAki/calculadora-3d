package com.example.trabalhocalculo3.mathMotor;

// Reúne os resultados dos cálculos
public class CalculationResult {
    private double rawVolume;
    private double mass;
    private double[] rawCenterOfMass;
    private double[][] inertiaTensor;

    // Cria o resultado com volume, massa, centro de massa e tensor de inércia já calculados.
    public CalculationResult(double rawVolume, double mass, double[] rawCenterOfMass, double[][] inertiaTensor) {
        this.rawVolume = rawVolume;
        this.mass = mass;
        this.rawCenterOfMass = rawCenterOfMass;
        this.inertiaTensor = inertiaTensor;
    }

    // Cria um resultado vazio (massa zero, centro na origem e tensor nulo), usado antes de algum modelo ser importado.
    public CalculationResult(){
        this.rawVolume = 1.0;
        this.mass = 0.0;
        this.rawCenterOfMass = new double[]{0, 0, 0};
        this.inertiaTensor = new double[][]{{0, 0, 0}, {0, 0, 0}, {0, 0, 0}};
    }

    // Retorna o volume na unidade original do modelo (sem conversão).
    public double getRawVolume() { return rawVolume; }
    // Retorna a massa calculada.
    public double getMass() { return mass; }
    // Retorna o centro de massa (x, y, z) nas coordenadas originais do modelo.
    public double[] getRawCenterOfMass() { return rawCenterOfMass; }
    // Retorna o tensor de inércia 3x3 em relação ao centro de massa.
    public double[][] getInertiaTensor() { return inertiaTensor; }

    // Define o tensor de inércia.
    public void setInertiaTensor(double[][] inertiaTensor) {
        this.inertiaTensor = inertiaTensor;
    }

    // Define a massa.
    public void setMass(double mass) {
        this.mass = mass;
    }

    // Define o centro de massa.
    public void setRawCenterOfMass(double[] rawCenterOfMass) {
        this.rawCenterOfMass = rawCenterOfMass;
    }

    // Define o volume.
    public void setRawVolume(double rawVolume) {
        this.rawVolume = rawVolume;
    }
}