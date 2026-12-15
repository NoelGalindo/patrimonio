package com.xochitepec.patrimonio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.nio.charset.StandardCharsets;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** Alta de bien mueble como la hace la pantalla: multipart con los datos (JSON) y la foto obligatoria. */
public final class AltaMueble {

    /** Inicio de un JPEG válido (basta para la validación por contenido). */
    public static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0, 1 };

    private AltaMueble() {
    }

    public static MockMultipartHttpServletRequestBuilder con(String datosJson) {
        return sinFoto(datosJson).file(foto(JPEG));
    }

    public static MockMultipartHttpServletRequestBuilder sinFoto(String datosJson) {
        return multipart("/api/bienes/muebles")
                .file(new MockMultipartFile("datos", "", "application/json", datosJson.getBytes(StandardCharsets.UTF_8)));
    }

    public static MockMultipartFile foto(byte[] contenido) {
        return new MockMultipartFile("foto", "foto-del-bien.jpg", "image/jpeg", contenido);
    }
}
