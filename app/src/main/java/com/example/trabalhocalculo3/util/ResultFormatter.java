package com.example.trabalhocalculo3.util;

import static com.example.trabalhocalculo3.mathMotor.ConvertUnits.convertDensity;
import static com.example.trabalhocalculo3.mathMotor.ConvertUnits.convertVolume;
import com.example.trabalhocalculo3.mathMotor.CalculationResult;

import java.util.Locale;

// Reúne a lógica de conversão de unidades, tratamentos e formatação
// de strings de resultados
public class ResultFormatter {

    // Troca por zero valores muito pequenos (|v| < 1e-9), evitando exibir ruído numérico como "-0,00".
    public static double tratarZero(double value) {
        return Math.abs(value) < 1e-9 ? 0.0 : value;
    }

    // Monta o texto do rótulo de densidade, convertida para a unidade de exibição.
    public static String formatDensityLabel(double density, Unit modelUnit, Unit displayUnit) {
        double displayedDensity = convertDensity(density, modelUnit, displayUnit);
        return String.format("Densidade (kg/%s): %.6f", displayUnit.getVolumeSymbol(), displayedDensity);
    }

    // Monta o texto com volume, massa e centro de massa, convertidos para a unidade de exibição.
    // O tensor de inércia é exibido à parte (formatInertiaTensor / describeInertiaTensor).
    public static String formatResults(CalculationResult result, Unit modelUnit, Unit displayUnit) {
        if (result == null) return "";

        double displayedVolume = convertVolume(result.getRawVolume(), modelUnit, displayUnit);
        double factor = modelUnit.getMetersPerUnit() / displayUnit.getMetersPerUnit();

        double[] cm = result.getRawCenterOfMass();
        double cmX = cm[0] * factor;
        double cmY = cm[1] * factor;
        double cmZ = cm[2] * factor;

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Volume: %.9f %s\nMassa: %.2f kg\nCentro de massa: (%.2f, %.2f, %.2f) %s",
                displayedVolume, displayUnit.getVolumeSymbol(), result.getMass(), cmX, cmY, cmZ, displayUnit.getSymbol()));
        return sb.toString();
    }

    // Converte um gradiente de densidade (massa / comprimento⁴) entre unidades.
    public static double convertDensityGradient(double value, Unit from, Unit to) {
        double f = to.getMetersPerUnit() / from.getMetersPerUnit();
        return value * f * f * f * f;
    }
    // ===================== Tensor de inércia =====================

    static final String[] AXES = {"X", "Y", "Z"};
    private static final int CELL = 11; // largura de cada coluna da tabela (fonte monoespaçada)

    // Unidade do tensor na unidade de exibição, ex.: "kg·cm²".
    public static String inertiaUnitLabel(Unit displayUnit) {
        return "kg·" + displayUnit.getSymbol() + "²";
    }

    // Converte o tensor (kg·unidade² do modelo) para kg·unidade² de exibição: cada termo tem
    // comprimento², então é multiplicado por k², com k = (m por unidade do modelo) / (m por unidade exibida).
    public static double[][] convertInertia(double[][] t, Unit modelUnit, Unit displayUnit) {
        double k = modelUnit.getMetersPerUnit() / displayUnit.getMetersPerUnit();
        double k2 = k * k;
        double[][] out = new double[3][3];
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++)
                out[i][j] = tratarZero(t[i][j] * k2);
        return out;
    }

    // Monta a tabela do tensor com os eixos identificados nas linhas e colunas, para fonte monoespaçada:
    //
    //              X          Y          Z
    //   X    1.667e-01  0.000      0.000
    //   Y    ...
    public static String formatInertiaTensor(CalculationResult result, Unit modelUnit, Unit displayUnit) {
        if (result == null) return "";
        double[][] t = convertInertia(result.getInertiaTensor(), modelUnit, displayUnit);
        StringBuilder sb = new StringBuilder();
        sb.append(pad("", 3));
        for (String ax : AXES) sb.append(pad(ax, CELL));
        for (int i = 0; i < 3; i++) {
            sb.append('\n').append(pad(AXES[i], 3));
            for (int j = 0; j < 3; j++) sb.append(pad(formatNumber(t[i][j]), CELL));
        }
        return sb.toString();
    }

    // Gera a leitura do tensor em linguagem simples: o que cada eixo significa para esta peça,
    // qual eixo é mais fácil/difícil de girar e se X, Y, Z já são eixos principais.
    public static String describeInertiaTensor(CalculationResult result, Unit modelUnit, Unit displayUnit) {
        if (result == null || result.getMass() <= 0) {
            return "Importe um modelo para ver a leitura do tensor.";
        }
        double[][] t = convertInertia(result.getInertiaTensor(), modelUnit, displayUnit);
        String u = inertiaUnitLabel(displayUnit);
        StringBuilder sb = new StringBuilder();

        // Diagonal: momentos de inércia em torno de cada eixo
        sb.append("Diagonal — resistência a girar em torno de cada eixo:");
        for (int i = 0; i < 3; i++) {
            String ax = AXES[i];
            sb.append(String.format(Locale.ROOT, "\n• I%s%s = %s %s (giro em torno de %s)",
                    ax.toLowerCase(Locale.ROOT), ax.toLowerCase(Locale.ROOT), formatNumber(t[i][i]).trim(), u, ax));
        }

        double hi = Math.max(t[0][0], Math.max(t[1][1], t[2][2]));
        double lo = Math.min(t[0][0], Math.min(t[1][1], t[2][2]));
        double scale = Math.max(Math.abs(hi), 1e-300);
        if ((hi - lo) / scale < 1e-6) {
            sb.append("\n\nOs três momentos são iguais: a peça resiste igualmente a girar em torno de X, Y e Z.");
        } else {
            // Eixos empatados (ex.: peça simétrica) aparecem juntos, em vez de um ser escolhido por ruído numérico
            sb.append("\n\nMais difícil de girar: em torno de ").append(axesNear(t, hi, scale))
              .append(" (massa mais afastada do eixo).")
              .append("\nMais fácil de girar: em torno de ").append(axesNear(t, lo, scale))
              .append(" (massa mais próxima do eixo).");
        }

        // Fora da diagonal: produtos de inércia
        int[][] pairs = {{0, 1}, {0, 2}, {1, 2}};
        StringBuilder off = new StringBuilder();
        for (int[] pr : pairs) {
            double v = t[pr[0]][pr[1]];
            if (Math.abs(v) / scale > 1e-6) {
                String a = AXES[pr[0]], b = AXES[pr[1]];
                off.append(String.format(Locale.ROOT, "\n• I%s%s = %s %s (plano %s%s)",
                        a.toLowerCase(Locale.ROOT), b.toLowerCase(Locale.ROOT), formatNumber(-v).trim(), u, a, b));
            }
        }
        if (off.length() == 0) {
            sb.append("\n\nFora da diagonal ≈ 0: X, Y e Z já são os eixos principais de inércia. "
                    + "A massa é simétrica em relação a eles e girar em torno de um eixo não provoca "
                    + "oscilação nos outros.");
        } else {
            sb.append("\n\nFora da diagonal ≠ 0 (produtos de inércia) — a massa está distribuída de forma "
                    + "assimétrica em:").append(off)
              .append("\nNesse caso os eixos principais da peça são inclinados em relação a X, Y e Z.");
        }

        sb.append("\n\nEixos: os do arquivo STL (Z vertical, padrão CAD), com origem no centro de massa.");
        return sb.toString();
    }

    // Lista os eixos cujo momento de inércia é igual (dentro da tolerância) ao valor dado, ex.: "X e Y".
    private static String axesNear(double[][] t, double value, double scale) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            if (Math.abs(t[i][i] - value) / scale < 1e-6) {
                if (sb.length() > 0) sb.append(" e ");
                sb.append(AXES[i]);
            }
        }
        return sb.toString();
    }

    // 4 algarismos significativos; o Java passa sozinho para notação científica em valores muito grandes ou pequenos.
    static String formatNumber(double v) {
        if (v == 0) return "0";
        return String.format(Locale.ROOT, "%.4g", v);
    }

    // Alinha o texto à direita numa coluna de largura fixa.
    private static String pad(String s, int width) {
        StringBuilder sb = new StringBuilder();
        for (int i = s.length(); i < width; i++) sb.append(' ');
        return sb.append(s).toString();
    }
}
