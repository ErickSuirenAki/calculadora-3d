package com.example.trabalhocalculo3.mesh;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class MeshImporterProgressTest {
    @Test
    public void binaryImportReportsBytesReadThenIndeterminateParsing() {
        ByteBuffer data = ByteBuffer.allocate(134).order(ByteOrder.LITTLE_ENDIAN);
        data.position(80);
        data.putInt(1);
        data.position(96);
        data.putFloat(0).putFloat(0).putFloat(0);
        data.putFloat(1).putFloat(0).putFloat(0);
        data.putFloat(0).putFloat(1).putFloat(0);
        ByteArrayInputStream input = new ByteArrayInputStream(data.array()) {
            @Override
            public int read(byte[] buffer, int offset, int length) {
                return super.read(buffer, offset, Math.min(67, length));
            }
        };
        List<Integer> progress = new ArrayList<>();

        Mesh3D mesh = MeshImporter.importStl(input, data.capacity(), progress::add);

        assertEquals(1, mesh.getTriangleCount());
        assertEquals(Arrays.asList(0, 50, 100, MeshImporter.INDETERMINATE_PROGRESS), progress);
    }

    @Test
    public void asciiImportWithUnknownSizeRemainsIndeterminate() {
        byte[] data = ("solid sample\nfacet normal 0 0 1\nouter loop\n"
                + "vertex 0 0 0\nvertex 1 0 0\nvertex 0 1 0\n"
                + "endloop\nendfacet\nendsolid sample\n").getBytes(StandardCharsets.US_ASCII);
        List<Integer> progress = new ArrayList<>();

        Mesh3D mesh = MeshImporter.importStl(new ByteArrayInputStream(data), -1, progress::add);

        assertEquals(1, mesh.getTriangleCount());
        assertEquals(Collections.singletonList(MeshImporter.INDETERMINATE_PROGRESS), progress);
        assertEquals(1, MeshImporter.importStl(new ByteArrayInputStream(data)).getTriangleCount());
    }
}
