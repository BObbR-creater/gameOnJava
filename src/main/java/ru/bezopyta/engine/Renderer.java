package ru.bezopyta.engine;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL13C.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13C.glActiveTexture;

public class Renderer {
    private final ShaderProgram shader;
    private final Mesh cube;
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f view = new Matrix4f();
    private final Matrix4f model = new Matrix4f();

    public Renderer(int width, int height) {
        float aspect = (float) width / height;
        projection.perspective((float) Math.toRadians(75.0), aspect, 0.08f, 45.0f);

        String vs = """
                #version 330 core
                layout (location = 0) in vec3 aPos;
                layout (location = 1) in vec3 aNormal;
                layout (location = 2) in vec2 aTexCoord;

                uniform mat4 uModel;
                uniform mat4 uView;
                uniform mat4 uProjection;

                out vec3 vFragPos;
                out vec3 vNormal;
                out vec2 vTexCoord;

                void main() {
                    vec4 worldPos = uModel * vec4(aPos, 1.0);
                    vFragPos = worldPos.xyz;
                    vNormal = mat3(transpose(inverse(uModel))) * aNormal;
                    vTexCoord = aTexCoord;
                    gl_Position = uProjection * uView * worldPos;
                }
                """;

        String fs = """
                #version 330 core
                in vec3 vFragPos;
                in vec3 vNormal;
                in vec2 vTexCoord;

                out vec4 FragColor;

                uniform sampler2D uTexture;
                uniform vec3 uTint;
                uniform vec3 uCamPos;
                uniform vec3 uCamDir;
                uniform float uTime;
                uniform int uIsEmissive;
                uniform vec3 uDronePos;
                uniform float uDroneAlert;

                uniform vec3 uLamp0;
                uniform vec3 uLamp1;
                uniform vec3 uLamp2;
                uniform vec3 uLamp3;

                float hash(vec2 p) {
                    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
                }

                void main() {
                    vec4 texColor = texture(uTexture, vTexCoord) * vec4(uTint, 1.0);

                    vec3 toFrag = vFragPos - uCamPos;
                    float dist = length(toFrag);
                    vec3 L = toFrag / max(dist, 0.001);
                    vec3 norm = normalize(vNormal);

                    // Эмиссивные объекты (экраны, глаза, лампы)
                    if (uIsEmissive == 1) {
                        float fog = clamp((dist - 8.0) / 22.0, 0.0, 1.0);
                        vec3 c = mix(texColor.rgb, vec3(0.01, 0.01, 0.015), fog);
                        FragColor = vec4(c, 1.0);
                        return;
                    }

                    // 1. Направленный конус фонарика от игрока
                    float spot = smoothstep(0.68, 0.90, dot(L, normalize(uCamDir)));
                    // Мерцание фонарика (особенно при тревоге)
                    float flicker = 0.92 + 0.08 * sin(uTime * 37.0) * sin(uTime * 13.0);
                    float atten = 1.0 / (1.0 + 0.14 * dist + 0.045 * dist * dist);
                    float diffuse = max(dot(norm, -L), 0.0);
                    float flashlight = spot * atten * (0.35 + 0.65 * diffuse) * 3.1 * flicker;
                    float wideGlow = atten * 0.18; // Слабый общий подсвет вокруг

                    // 2. Мерцающие аварийные потолочные лампы
                    vec3 lampLight = vec3(0.0);
                    vec3 lamps[4] = vec3[](uLamp0, uLamp1, uLamp2, uLamp3);
                    for (int i = 0; i < 4; i++) {
                        if (lamps[i].y > 0.0) {
                            vec3 d = lamps[i] - vFragPos;
                            float ld = length(d);
                            float lAtt = 1.0 / (1.0 + 0.35 * ld + 0.25 * ld * ld);
                            float lDiff = max(dot(norm, normalize(d)), 0.0);
                            // Мерцание лампы
                            float lflick = 0.55 + 0.45 * sin(uTime * (7.0 + i * 3.0) + i);
                            lampLight += vec3(0.85, 0.82, 0.65) * lAtt * (0.25 + 0.75 * lDiff) * lflick * 1.4;
                        }
                    }

                    // 3. Красный прожектор ATS-Дрона
                    vec3 droneLight = vec3(0.0);
                    if (uDronePos.y > 0.0) {
                        vec3 dVec = uDronePos - vFragPos;
                        float dd = length(dVec);
                        float dAtt = 1.0 / (1.0 + 0.5 * dd + 0.35 * dd * dd);
                        float dDiff = max(dot(norm, normalize(dVec)), 0.0);
                        float alertBoost = 1.0 + uDroneAlert * 1.8;
                        droneLight = vec3(1.0, 0.04, 0.02) * dAtt * (0.3 + 0.7 * dDiff) * alertBoost * 1.6;
                    }

                    // Суммарный свет: очень тёмный ambient для хоррора
                    vec3 ambient = vec3(0.022, 0.024, 0.028);
                    vec3 totalLight = ambient + vec3(1.0, 0.96, 0.88) * (flashlight + wideGlow) + lampLight + droneLight;
                    vec3 lit = texColor.rgb * totalLight;

                    // Плотный чёрный туман вдали
                    float fogFactor = clamp((dist - 3.0) / 15.0, 0.0, 1.0);
                    vec3 finalColor = mix(lit, vec3(0.008, 0.010, 0.014), fogFactor);

                    // Плёночное зерно
                    float grain = (hash(gl_FragCoord.xy + fract(uTime) * 100.0) - 0.5) * 0.045;
                    finalColor = max(vec3(0.0), finalColor + grain);

                    FragColor = vec4(finalColor, 1.0);
                }
                """;

        shader = new ShaderProgram(vs, fs);
        cube = new Mesh();
    }

    public void beginFrame(Vector3f camPos, Vector3f camDir, float bobY, float time,
                           Vector3f dronePos, float droneAlert, Vector3f[] lamps) {
        glClearColor(0.005f, 0.006f, 0.008f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        Vector3f eye = new Vector3f(camPos.x, camPos.y + bobY, camPos.z);
        Vector3f target = new Vector3f(eye).add(camDir);

        view.identity().lookAt(eye, target, new Vector3f(0, 1, 0));

        shader.bind();
        shader.setMat4("uProjection", projection);
        shader.setMat4("uView", view);
        shader.setVec3("uCamPos", eye.x, eye.y, eye.z);
        shader.setVec3("uCamDir", camDir.x, camDir.y, camDir.z);
        shader.setFloat("uTime", time);
        shader.setVec3("uDronePos", dronePos.x, dronePos.y, dronePos.z);
        shader.setFloat("uDroneAlert", droneAlert);

        for (int i = 0; i < 4; i++) {
            if (i < lamps.length) {
                shader.setVec3("uLamp" + i, lamps[i].x, lamps[i].y, lamps[i].z);
            } else {
                shader.setVec3("uLamp" + i, 0, -100, 0);
            }
        }

        shader.setInt("uTexture", 0);
        glActiveTexture(GL_TEXTURE0);
    }

    public void drawBox(float x, float y, float z, float sx, float sy, float sz,
                        float rotYDeg, int textureId, float r, float g, float b, boolean emissive) {
        model.identity()
                .translate(x, y, z)
                .rotateY((float) Math.toRadians(rotYDeg))
                .scale(sx, sy, sz);

        shader.setMat4("uModel", model);
        shader.setVec3("uTint", r, g, b);
        shader.setInt("uIsEmissive", emissive ? 1 : 0);
        glBindTexture(GL_TEXTURE_2D, textureId);
        cube.render();
    }

    public void endFrame() {
        shader.unbind();
    }
}