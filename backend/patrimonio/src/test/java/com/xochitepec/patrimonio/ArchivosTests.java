package com.xochitepec.patrimonio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.jayway.jsonpath.JsonPath;
import com.xochitepec.patrimonio.catalogo.Area;
import com.xochitepec.patrimonio.catalogo.AreaRepository;
import com.xochitepec.patrimonio.catalogo.DireccionGeneral;
import com.xochitepec.patrimonio.catalogo.DireccionGeneralRepository;
import com.xochitepec.patrimonio.usuario.RolNombre;
import com.xochitepec.patrimonio.usuario.RolRepository;
import com.xochitepec.patrimonio.usuario.Usuario;
import com.xochitepec.patrimonio.usuario.UsuarioRepository;

/** Foto de muebles, PDF de vehículos e inmuebles, y resguardante calculado del titular del área. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class ArchivosTests {

    private static final String PASSWORD = "Secreta123";
    private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D };
    private static final byte[] PDF = "%PDF-1.4\n% prueba\n1 0 obj << >> endobj\n%%EOF".getBytes(StandardCharsets.ISO_8859_1);

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired DireccionGeneralRepository direcciones;
    @Autowired AreaRepository areas;
    @Autowired RolRepository roles;
    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Value("${app.archivos.dir}") String carpeta;

    Area areaA;
    Area areaB;

    @BeforeEach
    void datos() throws IOException {
        // Los ids se reinician en cada prueba: la carpeta de archivos de prueba también
        Path raiz = Path.of(carpeta);
        if (Files.exists(raiz)) {
            try (Stream<Path> todo = Files.walk(raiz)) {
                todo.sorted(java.util.Comparator.reverseOrder()).filter(p -> !p.equals(raiz)).forEach(p -> p.toFile().delete());
            }
        }
        jdbc.sql("""
                TRUNCATE bien_archivo, bien_eliminado_dato, bien_eliminado, bien_historial_cambio, bien_historial,
                         solicitud_traspaso_detalle, solicitud_traspaso, folio_consecutivo,
                         bien_mueble, bien_inmueble, vehiculo, usuario, area, direccion_general
                RESTART IDENTITY CASCADE
                """).update();
        DireccionGeneral dg = new DireccionGeneral();
        dg.setNombre("Presidencia");
        direcciones.save(dg);
        areaA = area("Informática", "Ana Titular", dg);
        areaB = area("Jurídico", "Beto Titular", dg);
        usuario("admin@x.mx", RolNombre.ADMINISTRADOR, null);
        usuario("patrimonio@x.mx", RolNombre.PATRIMONIO, null);
        usuario("usuarioa@x.mx", RolNombre.USUARIO, areaA);
        usuario("usuariob@x.mx", RolNombre.USUARIO, areaB);
    }

    @Test
    void altaDeMuebleExigeUnaFotoValidaYElResguardanteEsElTitular() throws Exception {
        String patrimonio = auth("patrimonio@x.mx");
        mvc.perform(AltaMueble.sinFoto(mueble("M-1")).header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("La foto del bien es obligatoria"));
        // Un PDF con nombre .jpg no pasa: se revisa el contenido
        mvc.perform(AltaMueble.sinFoto(mueble("M-1")).file(AltaMueble.foto(PDF)).header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje", Matchers.containsString("JPG, PNG o WEBP")));
        assertThat(jdbc.sql("SELECT count(*) FROM bien_mueble").query(Long.class).single()).isZero();

        long id = idDe(mvc.perform(AltaMueble.con(mueble("M-1")).header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.foto.nombre").value("foto-del-bien.jpg"))
                .andExpect(jsonPath("$.foto.contentType").value("image/jpeg"))
                .andExpect(jsonPath("$.resguardante.nombre").value("Ana Titular"))
                .andExpect(jsonPath("$.resguardante.cargo").value("Titular de Informática"))
                .andReturn());

        mvc.perform(get("/api/bienes/muebles/" + id + "/foto").header(HttpHeaders.AUTHORIZATION, auth("usuarioa@x.mx")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(AltaMueble.JPEG));
        mvc.perform(get("/api/bienes/muebles/" + id + "/foto").header(HttpHeaders.AUTHORIZATION, auth("usuariob@x.mx")))
                .andExpect(status().isNotFound());
        // El listado trae la foto de cada bien
        mvc.perform(get("/api/bienes/muebles").header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(jsonPath("$.contenido[0].foto.nombre").value("foto-del-bien.jpg"));
    }

    @Test
    void reemplazarLaFotoQuedaEnElHistorialYBorraLaAnterior() throws Exception {
        long id = crearMueble("M-2");
        MockMultipartFile nueva = new MockMultipartFile("archivo", "nueva.png", "image/png", PNG);
        mvc.perform(multipart("/api/bienes/muebles/" + id + "/foto").file(nueva)
                .header(HttpHeaders.AUTHORIZATION, auth("usuarioa@x.mx")))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/bienes/muebles/" + id + "/foto").file(nueva)
                .header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("nueva.png"));

        mvc.perform(get("/api/bienes/muebles/" + id + "/historial").header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(jsonPath("$[0].accion").value("EDICION"))
                .andExpect(jsonPath("$[0].cambios[0].campo").value("foto"))
                .andExpect(jsonPath("$[0].cambios[0].anterior").value("foto-del-bien.jpg"))
                .andExpect(jsonPath("$[0].cambios[0].nuevo").value("nueva.png"));
        assertThat(archivosEnDisco("mueble", id)).isEqualTo(1);
        mvc.perform(get("/api/bienes/muebles/" + id + "/foto").header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(content().contentType("image/png"));
    }

    @Test
    void vehiculoEInmuebleGuardanUnPdfConSuDocumentacion() throws Exception {
        String patrimonio = auth("patrimonio@x.mx");
        long vehiculo = idDe(mvc.perform(post("/api/bienes/vehiculos").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"noInventario":"V-1","marca":"NISSAN","areaId":%d,"cuentaContableId":%d}
                        """.formatted(areaB.getId(), cuenta("1.2.4.4.1")))
                .header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documento").doesNotExist())
                .andReturn());
        String url = "/api/bienes/vehiculos/" + vehiculo + "/documento";
        mvc.perform(multipart(url).file(new MockMultipartFile("archivo", "factura.png", "image/png", PNG))
                .header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El documento debe ser un archivo PDF"));
        mvc.perform(multipart(url).file(new MockMultipartFile("archivo", "Factura y tarjeta de circulación.pdf",
                "application/pdf", PDF)).header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Factura y tarjeta de circulación.pdf"));

        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, auth("usuariob@x.mx")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, Matchers.startsWith("inline")))
                .andExpect(content().bytes(PDF));
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, auth("usuarioa@x.mx")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/bienes/vehiculos/" + vehiculo).header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(jsonPath("$.documento.contentType").value("application/pdf"));

        long inmueble = idDe(mvc.perform(post("/api/bienes/inmuebles").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"noExpediente":"E-1","denominacion":"OFICINAS","areaId":%d,"cuentaContableId":%d}
                        """.formatted(areaA.getId(), cuenta("1.2.3.3")))
                .header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(multipart("/api/bienes/inmuebles/" + inmueble + "/documento")
                .file(new MockMultipartFile("archivo", "escrituras.pdf", "application/pdf", PDF))
                .header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(status().isOk());
        mvc.perform(get("/api/bienes/inmuebles/" + inmueble + "/historial").header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(jsonPath("$[0].cambios[0].campo").value("documento"))
                .andExpect(jsonPath("$[0].cambios[0].nuevo").value("escrituras.pdf"));
        // Los muebles no tienen PDF: su archivo es la foto
        mvc.perform(get("/api/bienes/muebles/1/documento").header(HttpHeaders.AUTHORIZATION, patrimonio))
                .andExpect(status().isNotFound());
    }

    @Test
    void elResguardanteEsSiempreElTitularActual() throws Exception {
        long id = crearMueble("M-3");
        jdbc.sql("UPDATE area SET nombre_cargo = 'Nuevo Titular' WHERE id = ?").param(areaA.getId()).update();
        mvc.perform(get("/api/bienes/muebles/" + id).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(jsonPath("$.resguardante.nombre").value("Nuevo Titular"));
        jdbc.sql("UPDATE area SET nombre_cargo = NULL WHERE id = ?").param(areaA.getId()).update();
        mvc.perform(get("/api/bienes/muebles/" + id).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(jsonPath("$.resguardante").doesNotExist());
    }

    @Test
    void laEliminacionDefinitivaBorraElArchivo() throws Exception {
        long id = crearMueble("M-4");
        assertThat(archivosEnDisco("mueble", id)).isEqualTo(1);
        mvc.perform(delete("/api/bienes/muebles/" + id).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/bienes/muebles/" + id + "/eliminar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"justificacion\":\"Capturado dos veces por error\"}")
                .header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(status().isNoContent());
        assertThat(archivosEnDisco("mueble", id)).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM bien_archivo").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT valor FROM bien_eliminado_dato WHERE campo = 'archivos'").query(String.class).single())
                .contains("foto-del-bien.jpg");
    }

    // ---------- Utilidades ----------

    private long crearMueble(String inventario) throws Exception {
        return idDe(mvc.perform(AltaMueble.con(mueble(inventario)).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isCreated()).andReturn());
    }

    private String mueble(String inventario) {
        return """
                {"noControlInventario":"%s","descripcion":"ESCRITORIO","costo":4000,"fechaFactura":"2025-02-10",
                 "areaId":%d,"cuentaContableId":%d}
                """.formatted(inventario, areaA.getId(), cuenta("1.2.4.1.1"));
    }

    private long archivosEnDisco(String tipo, long bienId) throws IOException {
        Path dir = Path.of(carpeta, tipo, String.valueOf(bienId));
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isRegularFile).count();
        }
    }

    private long cuenta(String clave) {
        return jdbc.sql("SELECT id FROM cuenta_contable WHERE clave = ?").param(clave).query(Long.class).single();
    }

    private static long idDe(MvcResult r) throws Exception {
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private String auth(String correo) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\":\"%s\",\"password\":\"%s\"}".formatted(correo, PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        return "Bearer " + JsonPath.read(r.getResponse().getContentAsString(), "$.token");
    }

    private Area area(String nombre, String titular, DireccionGeneral dg) {
        Area a = new Area();
        a.setNombre(nombre);
        a.setNombreCargo(titular);
        a.setDireccionGeneral(dg);
        return areas.save(a);
    }

    private void usuario(String correo, RolNombre rol, Area area) {
        Usuario u = new Usuario();
        u.setNombre("Prueba");
        u.setApellidoPaterno(rol.name());
        u.setCorreo(correo);
        u.setPasswordHash(encoder.encode(PASSWORD));
        u.setRol(roles.findByNombre(rol).orElseThrow());
        u.setArea(area);
        u.setActivo(true);
        usuarios.save(u);
    }
}
