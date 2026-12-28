package ru.bezopyta.engine;

import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL30.*;

public class Mesh {
    private final int vaoId;
    private final int vboId;
    private final int eboId;
    private final int vertexCount;

    public Mesh() {
        float[] vertices = {
                // Передняя грань (+Z)
                -0.5f, -0.5f,  0.5f,  0,  0,  1,  0, 1,
                0.5f, -0.5f,  0.5f,  0,  0,  1,  1, 1,
                0.5f,  0.5f,  0.5f,  0,  0,  1,  1, 0,
                -0.5f,  0.5f,  0.5f,  0,  0,  1,  0, 0,
                // Задняя грань (-Z)
                -0.5f, -0.5f, -0.5f,  0,  0, -1,  1, 1,
                0.5f, -0.5f, -0.5f,  0,  0, -1,  0, 1,
                0.5f,  0.5f, -0.5f,  0,  0, -1,  0, 0,
                -0.5f,  0.5f, -0.5f,  0,  0, -1,  1, 0,
                // Левая грань (-X)
                -0.5f, -0.5f, -0.5f, -1,  0,  0,  0, 1,
                -0.5f, -0.5f,  0.5f, -1,  0,  0,  1, 1,
                -0.5f,  0.5f,  0.5f, -1,  0,  0,  1, 0,
                -0.5f,  0.5f, -0.5f, -1,  0,  0,  0, 0,
                // Правая грань (+X)
                0.5f, -0.5f, -0.5f,  1,  0,  0,  1, 1,
                0.5f, -0.5f,  0.5f,  1,  0,  0,  0, 1,
                0.5f,  0.5f,  0.5f,  1,  0,  0,  0, 0,
                0.5f,  0.5f, -0.5f,  1,  0,  0,  1, 0,
                // Верхняя грань (+Y)
                -0.5f,  0.5f, -0.5f,  0,  1,  0,  0, 1,
                0.5f,  0.5f, -0.5f,  0,  1,  0,  1, 1,
                0.5f,  0.5f,  0.5f,  0,  1,  0,  1, 0,
                -0.5f,  0.5f,  0.5f,  0,  1,  0,  0, 0,
                // Нижняя грань (-Y)
                -0.5f, -0.5f, -0.5f,  0, -1,  0,  0, 0,
                0.5f, -0.5f, -0.5f,  0, -1,  0,  1, 0,
                0.5f, -0.5f,  0.5f,  0, -1,  0,  1, 1,
                -0.5f, -0.5f,  0.5f,  0, -1,  0,  0, 1
        };

        int[] indices = {
                0, 1, 2, 2, 3, 0,
                4, 5, 6, 6, 7, 4,
                8, 9, 10, 10, 11, 8,
                12, 13, 14, 14, 15, 12,
                16, 17, 18, 18, 19, 16,
                20, 21, 22, 22, 23, 20
        };
        vertexCount = indices.length;

        vaoId = glGenVertexArrays();
        glBindVertexArray(vaoId);

        vboId = glGenBuffers();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer fb = stack.mallocFloat(vertices.length);
            fb.put(vertices).flip();
            glBindBuffer(GL_ARRAY_BUFFER, vboId);
            glBufferData(GL_ARRAY_BUFFER, fb, GL_STATIC_DRAW);
        }

        eboId = glGenBuffers();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer ib = stack.mallocInt(indices.length);
            ib.put(indices).flip();
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, eboId);
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, ib, GL_STATIC_DRAW);
        }

        int stride = 8 * Float.BYTES;
        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(1, 3, GL_FLOAT, false, stride, 3 * Float.BYTES);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(2, 2, GL_FLOAT, false, stride, 6 * Float.BYTES);
        glEnableVertexAttribArray(2);

        glBindVertexArray(0);
    }

    public void bind() {
        glBindVertexArray(vaoId);
    }

    public void unbind() {
        glBindVertexArray(0);
    }

    public void draw() {
        glDrawElements(GL_TRIANGLES, vertexCount, GL_UNSIGNED_INT, 0);
    }

    public void render() {
        bind();
        draw();
        unbind();
    }
}