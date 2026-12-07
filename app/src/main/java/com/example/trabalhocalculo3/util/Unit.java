package com.example.trabalhocalculo3.util;

public enum Unit {
    MILLIMETER(0.001, "mm"),
    CENTIMETER(0.01, "cm"),
    METER(1.0, "m");

    private final double metersPerUnit;
    private final String symbol;

    // Associa cada unidade ao seu fator de conversão para metros e ao seu símbolo.
    Unit(double metersPerUnit, String symbol) {
        this.metersPerUnit = metersPerUnit;
        this.symbol = symbol;
    }

    // Retorna quantos metros equivalem a 1 unidade.
    public double getMetersPerUnit() {
        return metersPerUnit;
    }

    // Retorna o símbolo da unidade (ex.: "mm").
    public String getSymbol() {
        return symbol;
    }

    // Retorna o símbolo da unidade de volume (ex.: "mm³").
    public String getVolumeSymbol() {
        return symbol + "³";
    }
}