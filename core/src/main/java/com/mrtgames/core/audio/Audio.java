package com.mrtgames.core.audio;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

/** Загружает звуковой ресурс один раз, чтобы не открывать файл во время игрового кадра. */
public class Audio {
    private final String track;
    private final double volume;
    private double level = 1.0;
    private Clip clip;
    private Clip overlapClip;
    private boolean preparationAttempted;
    private boolean overlapPreparationAttempted;

    public Audio(String track, double volume) {
        this.track = track;
        this.volume = volume;
    }

    /** Открывает основной клип один раз. При ошибке не повторяем загрузку в каждом кадре. */
    public void prepare() {
        if (preparationAttempted) return;
        preparationAttempted = true;
        clip = loadClip();
    }

    /** Второй голос позволяет следующему выстрелу прозвучать до окончания предыдущего. */
    public void prepareOverlapVoice() {
        if (overlapPreparationAttempted || isUnavailable()) return;
        overlapPreparationAttempted = true;
        overlapClip = loadClip();
    }

    public boolean isPlaying() {
        return isClipRunning(clip) || isClipRunning(overlapClip);
    }

    /** Останавливает текущий звук и запускает клип с начала. */
    public void sound() {
        if (level == 0 || isUnavailable()) return;
        clip.stop();
        clip.setFramePosition(0);
        clip.start();
    }

    /** Проигрывает звук в свободном голосе, не обрывая хвост предыдущего выстрела. */
    public void playPolyphonic() {
        if (level == 0 || isUnavailable()) return;
        Clip voice = !isClipRunning(clip) ? clip
                : overlapClip != null && overlapClip.isOpen() && !overlapClip.isRunning() ? overlapClip : null;
        if (voice == null) return;
        voice.setFramePosition(0);
        voice.start();
    }

    /** Воспроизводит подготовленный клип по кругу, пока его явно не остановят. */
    public void loop() {
        if (level == 0 || isUnavailable()) return;
        stopOverlapVoice();
        clip.stop();
        clip.setFramePosition(0);
        clip.loop(Clip.LOOP_CONTINUOUSLY);
    }

    /** Останавливает воспроизведение, но оставляет клип загруженным для следующего вызова. */
    public void stop() {
        if (clip != null && clip.isOpen()) {
            clip.stop();
            clip.setFramePosition(0);
        }
        stopOverlapVoice();
    }

    /** Останавливает клип и закрывает аудиолинию, освобождая системный ресурс. */
    public void dispose() {
        if (clip != null) {
            clip.stop();
            clip.close();
            clip = null;
        }
        if (overlapClip != null) {
            overlapClip.stop();
            overlapClip.close();
            overlapClip = null;
        }
    }

    /** При первом обращении подготавливает звук, если его не загрузили при запуске. */
    private boolean isUnavailable() {
        prepare();
        return clip == null || !clip.isOpen();
    }

    private Clip loadClip() {
        Clip preparedClip = null;
        try (InputStream resource = getClass().getResourceAsStream(track)) {
            if (resource == null) throw new IOException("Resource not found: " + track);
            try (BufferedInputStream buffered = new BufferedInputStream(resource);
                 AudioInputStream audioInput = AudioSystem.getAudioInputStream(buffered)) {
                preparedClip = AudioSystem.getClip();
                preparedClip.open(audioInput);
                applyVolume(preparedClip);
                return preparedClip;
            }
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException | IllegalArgumentException e) {
            if (preparedClip != null) preparedClip.close();
            System.err.println("Could not load audio resource " + track + ": " + e.getMessage());
            return null;
        }
    }

    private static boolean isClipRunning(Clip candidate) {
        return candidate != null && candidate.isOpen() && candidate.isRunning();
    }

    private void stopOverlapVoice() {
        if (overlapClip != null && overlapClip.isOpen()) {
            overlapClip.stop();
            overlapClip.setFramePosition(0);
        }
    }

    /** Сохраняет относительный баланс эффектов и обновляет оба голоса стрельбы. */
    public void setLevel(int percent) {
        level = Math.max(0, Math.min(100, percent)) / 100.0;
        if (level == 0) stop();
        if (clip != null) applyVolume(clip);
        if (overlapClip != null) applyVolume(overlapClip);
    }

    private void applyVolume(Clip voice) {
        if (!voice.isControlSupported(FloatControl.Type.MASTER_GAIN)) return;
        FloatControl control = (FloatControl) voice.getControl(FloatControl.Type.MASTER_GAIN);
        double linearVolume = Math.max(0.0, Math.min(1.0, volume * level));
        float targetGain = linearVolume <= 0.0
                ? control.getMinimum()
                : (float) (20.0 * Math.log10(linearVolume));
        targetGain = Math.max(control.getMinimum(), Math.min(control.getMaximum(), targetGain));
        control.setValue(targetGain);
    }
}
