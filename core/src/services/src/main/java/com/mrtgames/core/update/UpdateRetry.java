package com.mrtgames.core.update;

import javax.net.ssl.SSLHandshakeException;
import java.io.EOFException;
import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.security.cert.CertificateException;
import java.util.function.IntConsumer;

/** Повторяем только безопасные запросы чтения. Каждая загрузка начинает новый временный файл. */
final class UpdateRetry {
    private UpdateRetry() {}

    @FunctionalInterface interface Request<T> {
        T get() throws IOException, InterruptedException;
    }

    private static final class Temporary extends IOException {
        private static final long serialVersionUID = 1L;
        Temporary(int status) { super("GitHub HTTP " + status); }
    }

    static void validate(boolean trusted, int status) throws IOException {
        if (!trusted) throw new IOException("Неизвестный сервер обновлений");
        if (status == 408 || status == 500 || status == 502 || status == 503 || status == 504)
            throw new Temporary(status);
        if (status != 200) throw new IOException("GitHub HTTP " + status);
    }

    private static boolean transientError(IOException error) {
        boolean retry = false;
        for (Throwable cause=error; cause!=null; cause=cause.getCause()) {
            if (cause instanceof CertificateException || cause instanceof java.nio.file.FileSystemException)
                return false;
            if (cause instanceof Temporary || cause instanceof HttpTimeoutException ||
                    cause instanceof SocketTimeoutException || cause instanceof SocketException ||
                    cause instanceof UnknownHostException || cause instanceof EOFException ||
                    cause instanceof SSLHandshakeException) retry=true;
        }
        return retry;
    }

    static <T> T run(int attempts, Request<T> request, IntConsumer onRetry)
            throws IOException, InterruptedException {
        for (int i=1; ; i++) {
            try {
                return request.get();
            } catch (IOException error) {
                if (i>=attempts || !transientError(error)) throw error;
                onRetry.accept(i+1);
                Thread.sleep(400L*i);
            }
        }
    }
}
