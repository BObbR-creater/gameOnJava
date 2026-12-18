package ru.bezopyta.engine;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL20.*;

public class ShaderProgram {
    private final int programId;
    private final Map<String, Integer> uniforms = new HashMap<>();

    public ShaderProgram(String vertexSource, String fragmentSource) {
        int vs = compileShader(GL_VERTEX_SHADER, vertexSource);
        int fs = compileShader(GL_FRAGMENT_SHADER, fragmentSource);

        programId = glCreateProgram();
        glAttachShader(programId, vs);
        glAttachShader(programId, fs);
        glLinkProgram(programId);

        if (glGetProgrami(programId, GL_LINK_STATUS) == 0) {
            throw new RuntimeException("Ошибка линковки шейдера: " + glGetProgramInfoLog(programId));
        }

        glDeleteShader(vs);
        glDeleteShader(fs);
    }

    private int compileShader(int type, String source) {
        int id = glCreateShader(type);
        glShaderSource(id, source);
        glCompileShader(id);
        if (glGetShaderi(id, GL_COMPILE_STATUS) == 0) {
            throw new RuntimeException("Ошибка компиляции шейдера: " + glGetShaderInfoLog(id));
        }
        return id;
    }

    public void bind() { glUseProgram(programId); }
    public void unbind() { glUseProgram(0); }

    private int getUniform(String name) {
        return uniforms.computeIfAbsent(name, n -> glGetUniformLocation(programId, n));
    }

    public void setMat4(String name, Matrix4f value) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer fb = stack.mallocFloat(16);
            value.get(fb);
            glUniformMatrix4fv(getUniform(name), false, fb);
        }
    }

    public void setVec3(String name, Vector3f value) {
        glUniform3f(getUniform(name), value.x, value.y, value.z);
    }

    public void setVec3(String name, float x, float y, float z) {
        glUniform3f(getUniform(name), x, y, z);
    }

    public void setInt(String name, int value) {
        glUniform1i(getUniform(name), value);
    }

    public void setFloat(String name, float value) {
        glUniform1f(getUniform(name), value);
    }
}