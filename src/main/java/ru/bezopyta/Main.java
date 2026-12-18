package ru.bezopyta;

import ru.bezopyta.engine.Window;
import ru.bezopyta.game.Game;

public class Main {
    public static void main(String[] args) {
        Window window = new Window(1280, 720, "ОФИС 2027 // NEUROTECH 3D (OpenGL)");
        Game game = new Game(window);

        long lastTime = System.nanoTime();
        while (!window.shouldClose()) {
            long now = System.nanoTime();
            float dt = (now - lastTime) / 1_000_000_000.0f;
            lastTime = now;
            if (dt > 0.1f) dt = 0.1f;

            window.pollEvents();
            if (window.shouldClose()) break;

            game.update(dt);
            if (window.shouldClose()) break;

            window.swapBuffers();
        }

        window.close();
        System.exit(0);
    }
}