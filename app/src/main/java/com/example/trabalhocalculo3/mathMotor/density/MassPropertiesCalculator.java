package com.example.trabalhocalculo3.mathMotor.density;

import com.example.trabalhocalculo3.mathMotor.CalculationResult;
import com.example.trabalhocalculo3.mesh.Mesh3D;

// Passagem pela malha calculando volume, massa, centro de massa e tensor
public class MassPropertiesCalculator {

    // Calcula volume, massa, centro de massa e tensor de inércia em uma única passagem pela malha.
    // A densidade pode variar no espaço: ela é integrada em cada tetraedro por quadratura numérica.
    public static CalculationResult compute(Mesh3D mesh, DensityFunction rho) {
        float[] p = mesh.getPositions();
        double vol = 0, m = 0, mx = 0, my = 0, mz = 0;
        double sxx = 0, syy = 0, szz = 0, sxy = 0, sxz = 0, syz = 0;

        for (int i = 0; i < p.length; i += 9) {
            double ax = p[i],   ay = p[i+1], az = p[i+2];
            double bx = p[i+3], by = p[i+4], bz = p[i+5];
            double cx = p[i+6], cy = p[i+7], cz = p[i+8];

            // det J / 6 = volume orientado do tetraedro (O, A, B, C)
            double v = (ax*(by*cz - bz*cy) - ay*(bx*cz - bz*cx) + az*(bx*cy - by*cx)) / 6.0;
            vol += v;

            // Quadratura: ∭_T f dV ≈ V Σ w_i f(r(p_i))
            for (int q = 0; q < TetraQuadrature.W.length; q++) {
                double l1 = TetraQuadrature.BARY[q][1];
                double l2 = TetraQuadrature.BARY[q][2];
                double l3 = TetraQuadrature.BARY[q][3];
                // r = λA·A + λB·B + λC·C (a origem contribui com 0)
                double x = l1*ax + l2*bx + l3*cx;
                double y = l1*ay + l2*by + l3*cy;
                double z = l1*az + l2*bz + l3*cz;

                double dm = v * TetraQuadrature.W[q] * rho.evaluate(x, y, z); // ρ dV
                m   += dm;
                mx  += dm * x;   my  += dm * y;   mz  += dm * z;      // 1ª ordem
                sxx += dm * x*x; syy += dm * y*y; szz += dm * z*z;    // 2ª ordem
                sxy += dm * x*y; sxz += dm * x*z; syz += dm * y*z;
            }
        }

        // Normais para dentro → todos os sinais invertidos
        if (vol < 0) {
            vol = -vol; m = -m; mx = -mx; my = -my; mz = -mz;
            sxx = -sxx; syy = -syy; szz = -szz; sxy = -sxy; sxz = -sxz; syz = -syz;
        }
        if (Math.abs(m) < 1e-15) return new CalculationResult(vol, 0, new double[3], new double[3][3]);

        // Centro de massa: x̄ = (1/M) ∭ xρ dV
        double xc = mx / m, yc = my / m, zc = mz / m;

        // Steiner: segundos momentos em relação ao centro de massa
        double cxx = sxx - m*xc*xc, cyy = syy - m*yc*yc, czz = szz - m*zc*zc;
        double cxy = sxy - m*xc*yc, cxz = sxz - m*xc*zc, cyz = syz - m*yc*zc;

        double[][] I = {
                { cyy + czz, -cxy,       -cxz      },
                { -cxy,       cxx + czz, -cyz      },
                { -cxz,      -cyz,        cxx + cyy}
        };
        return new CalculationResult(vol, m, new double[]{xc, yc, zc}, I);
    }

    // Verifica se a densidade é não negativa em todos os vértices da malha.
    // Para densidade linear, o valor mínimo sempre ocorre em um vértice (seção 1.6).
    public static boolean isPhysicallyValid(Mesh3D mesh, DensityFunction rho) {
        float[] p = mesh.getPositions();
        for (int i = 0; i < p.length; i += 3)
            if (rho.evaluate(p[i], p[i+1], p[i+2]) < 0) return false;
        return true;
    }
}