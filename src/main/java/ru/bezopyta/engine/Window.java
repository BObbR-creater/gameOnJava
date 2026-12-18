package ru.bezopyta.engine;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL;

import static org.lwjgl.glfw.Callbacks.glfwFreeCallbacks;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryUtil.NULL;

public class Window {
    private long handle;
    private final int width;
    private final int height;
    private final boolean[] keys = new boolean[GLFW_KEY_LAST + 1];

    private double lastMouseX, lastMouseY;
    private boolean firstMouse = true;
    private float mouseDeltaX = 0, mouseDeltaY = 0;
    private boolean mouseCaptured = true;
    private boolean closed = false;

    public Window(int width, int height, String title) {
        this.width = width;
        this.height = height;

        GLFWErrorCallback.createPrint(System.err).set();
        if (!glfwInit()) throw new IllegalStateException("Не удалось инициализировать GLFW");

        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);

        handle = glfwCreateWindow(width, height, title, NULL, NULL);
        if (handle == NULL) throw new RuntimeException("Не удалось создать окно GLFW");

        GLFWVidMode vidMode = glfwGetVideoMode(glfwGetPrimaryMonitor());
        if (vidMode != null) {
            glfwSetWindowPos(handle, (vidMode.width() - width) / 2, (vidMode.height() - height) / 2);
        }

        glfwMakeContextCurrent(handle);
        glfwSwapInterval(1);
        glfwShowWindow(handle);
        GL.createCapabilities();

        glEnable(GL_DEPTH_TEST);
        glfwSetInputMode(handle, GLFW_CURSOR, GLFW_CURSOR_DISABLED);

        glfwSetCursorPosCallback(handle, (window, xpos, ypos) -> {
            if (!mouseCaptured) return;
            if (firstMouse) {
                lastMouseX = xpos;
                lastMouseY = ypos;
                firstMouse = false;
            }
            mouseDeltaX += (float) (xpos - lastMouseX);
            // В GLFW Y растёт вниз, поэтому lastMouseY - ypos даёт + при движении мыши ВВЕРХ
            mouseDeltaY += (float) (lastMouseY - ypos);
            lastMouseX = xpos;
            lastMouseY = ypos;
        });

        glfwSetKeyCallback(handle, (window, key, scancode, action, mods) -> {
            if (key >= 0 && key < keys.length) {
                if (action == GLFW_PRESS) keys[key] = true;
                else if (action == GLFW_RELEASE) keys[key] = false;
            }
        });
    }

    public boolean shouldClose() {
        if (closed) return true;
        return glfwWindowShouldClose(handle);
    }

    public void requestClose() {
        if (!closed) {
            glfwSetWindowShouldClose(handle, true);
        }
    }

    public void swapBuffers() {
        if (!closed) glfwSwapBuffers(handle);
    }

    public void pollEvents() {
        if (!closed) glfwPollEvents();
    }

    public void close() {
        if (closed) return;
        closed = true;

        glfwFreeCallbacks(handle);
        glfwDestroyWindow(handle);
        glfwTerminate();

        GLFWErrorCallback callback = glfwSetErrorCallback(null);
        if (callback != null) callback.free();
    }

    public boolean isKeyDown(int key) {
        return key >= 0 && key < keys.length && keys[key];
    }

    public void setMouseCaptured(boolean captured) {
        if (closed) return;
        this.mouseCaptured = captured;
        glfwSetInputMode(handle, GLFW_CURSOR, captured ? GLFW_CURSOR_DISABLED : GLFW_CURSOR_NORMAL);
        firstMouse = true;
    }

    public float consumeMouseDeltaX() {
        float v = mouseDeltaX;
        mouseDeltaX = 0;
        return v;
    }

    public float consumeMouseDeltaY() {
        float v = mouseDeltaY;
        mouseDeltaY = 0;
        return v;
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public long getHandle() { return handle; }
}