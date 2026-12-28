package ru.bezopyta.engine;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.Random;

public class SoundEngine {
    private static final float SAMPLE_RATE = 22050f;
    private final SourceDataLine line;
    private volatile boolean running = true;
    private final Thread thread;
    private final Random rnd = new Random();

    private volatile float tension = 0f;
    private volatile float droneProximity = 0f;
    private volatile float stepEnv = 0f;
    private volatile float stepPitch = 85f;
    private volatile float pickupEnv = 0f;
    private volatile float doorEnv = 0f;
    private volatile float lockerEnv = 0f;

    // Скример / крик дрона
    private volatile float screamTime = -1f;

    private double phaseHum = 0, phaseHum2 = 0, phasePickup = 0;
    private double phaseMelody = 0;
    private double phaseScream = 0;
    private int melodyNoteIndex = 0;
    private double melodyNoteTime = 0;
    private double melodyNoteFreq = 311.13;

    private static final double[] MELODY_HZ = {
            311.13, 440.00, 622.25, 554.37, 493.88, 440.00, 415.30, 311.13,
            293.66, 415.30, 587.33, 523.25, 466.16, 415.30, 392.00, 293.66
    };

    public SoundEngine() {
        SourceDataLine tempLine = null;
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
            tempLine = AudioSystem.getSourceDataLine(format);
            tempLine.open(format, 4096);
            tempLine.start();
        } catch (Exception e) {
            System.err.println("Аудио недоступно: " + e.getMessage());
            tempLine = null;
        }
        this.line = tempLine;

        thread = new Thread(this::audioLoop, "SoundEngine");
        thread.setDaemon(true);
        if (line != null) thread.start();
    }

    public void setTension(float t) {
        this.tension = Math.max(0f, Math.min(1f, t));
    }

    public void setDroneProximity(float p) {
        this.droneProximity = Math.max(0f, Math.min(1f, p));
    }

    public void triggerStep(boolean soft, boolean loud) {
        stepEnv = soft ? 0.45f : (loud ? 1.0f : 0.75f);
        stepPitch = loud ? 110f : 85f;
    }

    public void triggerPickup() {
        pickupEnv = 1.0f;
        phasePickup = 0;
    }

    public void triggerDoor() {
        doorEnv = 1.0f;
    }

    public void triggerLocker() {
        lockerEnv = 1.0f;
    }

    public void triggerScare() {
        screamTime = 0f;
        phaseScream = 0;
    }

    public void stop() {
        running = false;
        try { thread.join(300); } catch (InterruptedException ignored) {}
        if (line != null) {
            line.stop();
            line.close();
        }
    }

    private double softClip(double x) {
        return Math.tanh(x * 1.6);
    }

    private void audioLoop() {
        byte[] buf = new byte[1024];
        double t = 0;

        while (running) {
            for (int i = 0; i < buf.length; i += 2) {
                boolean screaming = screamTime >= 0f && screamTime < 1.8f;

                // 1. Гул офиса
                phaseHum += 2.0 * Math.PI * 55.0 / SAMPLE_RATE;
                phaseHum2 += 2.0 * Math.PI * 120.0 / SAMPLE_RATE;
                double hum = (Math.sin(phaseHum) * 0.12 + Math.sin(phaseHum2) * 0.035) * (screaming ? 0.2 : 1.0);
                double noise = (rnd.nextDouble() * 2.0 - 1.0) * (0.012 + tension * 0.035);

                // 2. Мелодия дрона
                double melodySound = 0;
                if (!screaming && droneProximity > 0.01f) {
                    double noteLen = 0.42 - tension * 0.12;
                    melodyNoteTime += 1.0 / SAMPLE_RATE;
                    if (melodyNoteTime >= noteLen) {
                        melodyNoteTime = 0;
                        melodyNoteIndex = (melodyNoteIndex + 1) % MELODY_HZ.length;
                        melodyNoteFreq = MELODY_HZ[melodyNoteIndex] * (1.0 + (rnd.nextDouble() - 0.5) * 0.012);
                        phaseMelody = 0;
                    }
                    phaseMelody += 2.0 * Math.PI * melodyNoteFreq / SAMPLE_RATE;
                    double noteT = melodyNoteTime / noteLen;
                    double decay = Math.exp(-noteT * 4.5);
                    double bell = Math.sin(phaseMelody)
                            + 0.45 * Math.sin(phaseMelody * 2.0)
                            + 0.2 * Math.sin(phaseMelody * 3.01);
                    melodySound = bell * decay * droneProximity * 0.34;
                }

                // 3. Тревожное сердцебиение
                double tensionSound = 0;
                if (!screaming && tension > 0.05f) {
                    double beat = Math.pow(Math.max(0, Math.sin(t * (3.5 + tension * 6.0))), 6.0);
                    tensionSound = Math.sin(t * 48.0 * Math.PI * 2.0) * beat * tension * 0.45;
                }

                // 4. Шаги
                double stepSound = 0;
                if (stepEnv > 0.005f) {
                    stepEnv *= 0.9962f;
                    stepSound = (Math.sin(t * stepPitch * 2 * Math.PI) * 0.4
                            + (rnd.nextDouble() - 0.5) * 0.5) * stepEnv * 0.35;
                }

                // 5. Подбор
                double pickupSound = 0;
                if (pickupEnv > 0.005f) {
                    pickupEnv *= 0.9985f;
                    phasePickup += 2.0 * Math.PI * (440.0 + (1.0 - pickupEnv) * 600.0) / SAMPLE_RATE;
                    pickupSound = Math.sin(phasePickup) * pickupEnv * 0.32;
                }

                // 6. Дверь / шкафчик
                double doorSound = 0;
                if (doorEnv > 0.005f) {
                    doorEnv *= 0.997f;
                    doorSound = ((rnd.nextDouble() - 0.5) * 0.6 + Math.sin(t * 65.0 * 2 * Math.PI) * 0.5) * doorEnv * 0.45;
                }
                double lockerSound = 0;
                if (lockerEnv > 0.005f) {
                    lockerEnv *= 0.995f;
                    lockerSound = ((rnd.nextDouble() - 0.5) * 0.8 + Math.sin(t * 180.0 * 2 * Math.PI) * 0.35) * lockerEnv * 0.42;
                }

                // 7. КРИК ATS-ДРОНА (жуткий металлический вопль с FM-модуляцией и искажением)
                double screamSound = 0;
                if (screaming) {
                    double p = screamTime / 1.8; // 0..1
                    // Частотно-модулированный визг вверх-вниз
                    double freq = 520.0 + 980.0 * Math.sin(screamTime * 11.0)
                            + 420.0 * Math.sin(screamTime * 43.0)
                            - 300.0 * p;
                    phaseScream += 2.0 * Math.PI * Math.max(120.0, freq) / SAMPLE_RATE;

                    double saw = (phaseScream % (2.0 * Math.PI)) / Math.PI - 1.0;
                    double sq = Math.signum(Math.sin(phaseScream * 0.5));
                    double sub = Math.sin(t * (65.0 - p * 25.0) * 2.0 * Math.PI);
                    double harshNoise = (rnd.nextDouble() * 2.0 - 1.0) * (0.45 + 0.4 * Math.sin(screamTime * 30.0));

                    double env = Math.min(1.0, screamTime * 25.0) * Math.max(0.0, 1.0 - p * p * 0.85);
                    double raw = (saw * 0.65 + sq * 0.3 + sub * 0.5 + harshNoise * 0.6);
                    screamSound = softClip(raw * 2.2) * env * 0.95;
                    screamTime += 1.0 / SAMPLE_RATE;
                }

                double sample = hum + noise + melodySound + tensionSound + stepSound
                        + pickupSound + doorSound + lockerSound + screamSound;

                if (screaming) {
                    sample = softClip(sample * 1.4);
                } else {
                    sample = Math.max(-1.0, Math.min(1.0, sample));
                }

                short pcm = (short) (sample * 32767);
                buf[i] = (byte) (pcm & 0xFF);
                buf[i + 1] = (byte) ((pcm >> 8) & 0xFF);
                t += 1.0 / SAMPLE_RATE;
            }
            try {
                line.write(buf, 0, buf.length);
            } catch (Exception e) {
                break;
            }
        }
    }
}