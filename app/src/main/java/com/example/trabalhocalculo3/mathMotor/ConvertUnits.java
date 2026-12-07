package com.example.trabalhocalculo3.mathMotor;

import com.example.trabalhocalculo3.util.Unit;

public class ConvertUnits {
    // Converte um volume de uma unidade para outra (o fator de comprimento é elevado ao cubo).
    public static double convertVolume(double value, Unit from, Unit to) {
        double factor = from.getMetersPerUnit() / to.getMetersPerUnit();
        return value * factor * factor * factor;
    }

   // Converte uma densidade (massa/volume) entre unidades; usa o fator inverso ao do volume, também elevado ao cubo.
   public static double convertDensity(double value, Unit from, Unit to) {
        double factor = to.getMetersPerUnit() / from.getMetersPerUnit();
        return value * factor * factor * factor;
    }
}
