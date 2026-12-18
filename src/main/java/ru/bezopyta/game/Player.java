package ru.bezopyta.game;

import org.joml.Vector3f;
import java.util.HashSet;
import java.util.Set;

public class Player {
    public final Vector3f position = new Vector3f(2.5f, 1.65f, 14.5f);
    public float yaw = -1.57f;
    public float pitch = 0f;
    public float bobTimer = 0f;
    public float stepDistance = 0f;
    public final Set<String> inventory = new HashSet<>();

    public boolean hasItem(String id) {
        return inventory.contains(id);
    }
}