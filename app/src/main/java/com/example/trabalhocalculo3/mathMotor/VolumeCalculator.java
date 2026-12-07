package com.example.trabalhocalculo3.mathMotor;

import com.example.trabalhocalculo3.mesh.Mesh3D;

public class VolumeCalculator {
    // Calcula o volume da malha somando o volume com sinal dos tetraedros formados pela origem e cada triângulo.
    // Retorna o valor absoluto, então funciona com as normais apontando para fora ou para dentro.
    public static double computeVolume(Mesh3D mesh){
        float[] positions = mesh.getPositions();
        double volume = 0.0;

        for(int i = 0; i < positions.length; i += 9){
            double x1 = positions[i];
            double y1 = positions[i + 1];
            double z1 = positions[i + 2];

            double x2 = positions[i + 3];
            double y2 = positions[i + 4];
            double z2 = positions[i + 5];

            double x3 = positions[i + 6];
            double y3 = positions[i + 7];
            double z3 = positions[i + 8];

            double v = x1 * (y2 * z3 - y3 * z2)
                     + y1 * (z2 * x3 - z3 * x2)
                     + z1 * (x2 * y3 - x3 * y2);

            volume += v / 6.0;
        }

        return Math.abs(volume);
    };
}
