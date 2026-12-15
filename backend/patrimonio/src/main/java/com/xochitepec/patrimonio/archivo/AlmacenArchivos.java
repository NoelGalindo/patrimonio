package com.xochitepec.patrimonio.archivo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Carpeta de archivos de los bienes (volumen del servidor). Las rutas las genera el sistema; nunca
 * vienen del usuario. Los borrados se aplican cuando la transacción termina, para que disco y base
 * de datos no se desfasen.
 */
@Component
public class AlmacenArchivos {

    private static final Logger log = LoggerFactory.getLogger(AlmacenArchivos.class);

    private final Path raiz;

    public AlmacenArchivos(@Value("${app.archivos.dir:./archivos}") String dir) {
        this.raiz = Path.of(dir).toAbsolutePath().normalize();
    }

    /** Escribe el archivo de forma atómica; si la transacción se revierte, lo borra. */
    public void guardar(String ruta, byte[] contenido) {
        Path destino = resolver(ruta);
        try {
            Files.createDirectories(destino.getParent());
            Path temporal = Files.createTempFile(destino.getParent(), ".subiendo-", ".tmp");
            Files.write(temporal, contenido);
            Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el archivo", e);
        }
        alTerminar(ruta, false);
    }

    /** Borra el archivo cuando la transacción se confirme (al reemplazar o eliminar). */
    public void borrarAlConfirmar(String ruta) {
        alTerminar(ruta, true);
    }

    public Resource leer(String ruta) {
        Path p = resolver(ruta);
        if (!Files.isRegularFile(p)) {
            throw new UncheckedIOException(new IOException("No existe el archivo " + ruta));
        }
        return new FileSystemResource(p);
    }

    public boolean existe(String ruta) {
        return Files.isRegularFile(resolver(ruta));
    }

    private Path resolver(String ruta) {
        Path p = raiz.resolve(ruta).normalize();
        if (!p.startsWith(raiz)) {
            throw new IllegalArgumentException("Ruta fuera de la carpeta de archivos");
        }
        return p;
    }

    /**
     * {@code alConfirmar=true}: borra tras commit (archivo reemplazado o eliminado).
     * {@code alConfirmar=false}: borra si hay rollback (archivo recién escrito que no llegó a la base).
     */
    private void alTerminar(String ruta, boolean alConfirmar) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            if (alConfirmar) {
                borrar(ruta);
            }
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int estado) {
                if ((alConfirmar && estado == STATUS_COMMITTED) || (!alConfirmar && estado != STATUS_COMMITTED)) {
                    borrar(ruta);
                }
            }
        });
    }

    private void borrar(String ruta) {
        try {
            Files.deleteIfExists(resolver(ruta));
        } catch (IOException e) {
            log.warn("No se pudo borrar el archivo {}", ruta, e);
        }
    }
}
