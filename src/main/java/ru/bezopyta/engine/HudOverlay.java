package ru.bezopyta.engine;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL13.glActiveTexture;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

public class HudOverlay {
    private final int width, height;
    private final BufferedImage image;
    private final int[] pixels;
    private final Graphics2D g2;

    private final int textureId;
    private final int vaoId;
    private final ShaderProgram shader;
    private final ByteBuffer uploadBuffer;

    public HudOverlay(int width, int height) {
        this.width = width;
        this.height = height;
        this.image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        this.pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        this.g2 = image.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        this.uploadBuffer = ByteBuffer.allocateDirect(width * height * 4);

        textureId = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, textureId);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);

        float[] quad = {
                -1f, -1f, 0f, 1f,
                1f, -1f, 1f, 1f,
                1f,  1f, 1f, 0f,
                -1f,  1f, 0f, 0f
        };

        vaoId = glGenVertexArrays();
        glBindVertexArray(vaoId);
        int vbo = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, quad, GL_STATIC_DRAW);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 4 * Float.BYTES, 0);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 4 * Float.BYTES, 2 * Float.BYTES);
        glEnableVertexAttribArray(1);
        glBindVertexArray(0);

        String vs = """
                #version 330 core
                layout (location = 0) in vec2 aPos;
                layout (location = 1) in vec2 aUV;
                out vec2 vUV;
                void main() {
                    vUV = aUV;
                    gl_Position = vec4(aPos, 0.0, 1.0);
                }
                """;

        String fs = """
                #version 330 core
                in vec2 vUV;
                out vec4 FragColor;
                uniform sampler2D uTex;
                void main() {
                    FragColor = texture(uTex, vUV);
                }
                """;

        shader = new ShaderProgram(vs, fs);
    }

    public Graphics2D begin() {
        g2.setComposite(AlphaComposite.Clear);
        g2.fillRect(0, 0, width, height);
        g2.setComposite(AlphaComposite.SrcOver);
        g2.setColor(Color.WHITE);
        return g2;
    }

    public void render() {
        uploadBuffer.clear();
        for (int i = 0; i < pixels.length; i++) {
            int argb = pixels[i];
            uploadBuffer.put((byte) ((argb >> 16) & 0xFF));
            uploadBuffer.put((byte) ((argb >> 8) & 0xFF));
            uploadBuffer.put((byte) (argb & 0xFF));
            uploadBuffer.put((byte) ((argb >> 24) & 0xFF));
        }
        uploadBuffer.flip();

        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);

        shader.bind();
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, textureId);
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, uploadBuffer);
        shader.setInt("uTex", 0);

        glBindVertexArray(vaoId);
        glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
        glBindVertexArray(0);

        shader.unbind();
        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
    }
}