package com.example.trabalhocalculo3.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.trabalhocalculo3.mathMotor.CalculationResult;

import org.junit.Test;

public class InertiaTensorFormatTest {

    // Cubo de 1 m, massa 1 kg: Ixx = Iyy = Izz = 1/6, produtos de inércia nulos.
    private CalculationResult cubo() {
        double i = 1.0 / 6.0;
        return new CalculationResult(1, 1, new double[]{0.5, 0.5, 0.5},
                new double[][]{{i, 0, 0}, {0, i, 0}, {0, 0, i}});
    }

    @Test
    public void tabelaIdentificaEixosNasLinhasEColunas() {
        String[] linhas = ResultFormatter.formatInertiaTensor(cubo(), Unit.METER, Unit.METER).split("\n");
        assertEquals(4, linhas.length);
        assertTrue(linhas[0].trim().matches("X\\s+Y\\s+Z"));
        assertTrue(linhas[1].trim().startsWith("X"));
        assertTrue(linhas[2].trim().startsWith("Y"));
        assertTrue(linhas[3].trim().startsWith("Z"));
        assertTrue(linhas[1].contains("0.1667"));
    }

    @Test
    public void conversaoDeUnidadeMultiplicaPorKAoQuadrado() {
        double[][] t = ResultFormatter.convertInertia(cubo().getInertiaTensor(), Unit.METER, Unit.CENTIMETER);
        assertEquals(1.0 / 6.0 * 1e4, t[0][0], 1e-9);
        assertEquals("kg·cm²", ResultFormatter.inertiaUnitLabel(Unit.CENTIMETER));
    }

    @Test
    public void cuboSimetricoTemEixosPrincipais() {
        String d = ResultFormatter.describeInertiaTensor(cubo(), Unit.METER, Unit.METER);
        assertTrue(d.contains("resiste igualmente"));
        assertTrue(d.contains("já são os eixos principais"));
    }

    @Test
    public void pecaAssimetricaApontaEixosEProdutos() {
        CalculationResult r = new CalculationResult(1, 1, new double[3],
                new double[][]{{3, -0.5, 0}, {-0.5, 2, 0}, {0, 0, 1}});
        String d = ResultFormatter.describeInertiaTensor(r, Unit.METER, Unit.METER);
        assertTrue(d.contains("Mais difícil de girar: em torno de X"));
        assertTrue(d.contains("Mais fácil de girar: em torno de Z"));
        assertTrue(d.contains("Ixy = 0.5000"));
        assertTrue(d.contains("plano XY"));
    }

    @Test
    public void eixosEmpatadosAparecemJuntos() {
        CalculationResult r = new CalculationResult(1, 1, new double[3],
                new double[][]{{2, 0, 0}, {0, 2 + 1e-12, 0}, {0, 0, 4}});
        String d = ResultFormatter.describeInertiaTensor(r, Unit.METER, Unit.METER);
        assertTrue(d.contains("Mais fácil de girar: em torno de X e Y"));
        assertTrue(d.contains("Mais difícil de girar: em torno de Z"));
    }

    @Test
    public void semModeloMostraAviso() {
        assertTrue(ResultFormatter.describeInertiaTensor(new CalculationResult(), Unit.METER, Unit.METER)
                .startsWith("Importe"));
    }
}
