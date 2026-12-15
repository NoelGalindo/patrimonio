package com.xochitepec.patrimonio;

import static com.xochitepec.patrimonio.importacion.LibroDePrueba.fila;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import com.xochitepec.patrimonio.importacion.LibroDePrueba;
import com.xochitepec.patrimonio.usuario.RolNombre;
import com.xochitepec.patrimonio.usuario.RolRepository;
import com.xochitepec.patrimonio.usuario.Usuario;
import com.xochitepec.patrimonio.usuario.UsuarioRepository;

import tools.jackson.databind.json.JsonMapper;

/** Carga de inventario desde Excel: análisis sin guardar, duplicados, confirmación y permisos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class ImportacionTests {

    private static final String PASSWORD = "Secreta123";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired DireccionGeneralRepository direcciones;
    @Autowired AreaRepository areas;
    @Autowired RolRepository roles;
    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;

    Area regiduria;

    @BeforeEach
    void datos() {
        jdbc.sql("""
                TRUNCATE bien_eliminado_dato, bien_eliminado, bien_historial_cambio, bien_historial,
                         solicitud_traspaso_detalle, solicitud_traspaso, folio_consecutivo,
                         bien_mueble, bien_inmueble, vehiculo, usuario, area, direccion_general
                RESTART IDENTITY CASCADE
                """).update();
        jdbc.sql("UPDATE parametro_sistema SET valor = 'ANIO_SIGUIENTE' WHERE clave = 'depreciacion.inicio'").update();
        DireccionGeneral dg = new DireccionGeneral();
        dg.setNombre("Cabildo");
        direcciones.save(dg);
        regiduria = area("Regiduría de Desarrollo Urbano, Vivienda y Obras Públicas", dg);
        area("Jurídico", dg);
        usuario("patrimonio@x.mx", RolNombre.PATRIMONIO);
        usuario("admin@x.mx", RolNombre.ADMINISTRADOR);
    }

    private MockMultipartFile excel() {
        return new MockMultipartFile("archivo", "Formato.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                LibroDePrueba.inventario("REGIDURÍA  DE DESARROLLO URBANO, VIVIENDA Y OBRAS PUBLICAS",
                        fila("0664-A", "ESCRITORIO", "S.M", "S.S", "BIEN", "SIN FACTURA DE LA COMPRA", 1198.89),
                        fila("0535-C", "MONITOR", "ACER V206HQL", "MM123", "BIEN", "22/04/2016 FAC. 351", 1018),
                        fila("0535-C", "MONITOR REPETIDO", "ACER", null, "BIEN", null, 1018),
                        fila("0546-B", "TROFEO", null, null, "REGULAR", "SIN FACTURA DE LA COMPRA", 500)));
    }

    @Test
    void analizarNoGuardaYSugiereAreaYCuentas() throws Exception {
        mvc.perform(multipart("/api/importaciones/muebles/analizar").file(excel())
                .header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivo").value("Formato.xlsx"))
                .andExpect(jsonPath("$.areaSugerida.id").value(regiduria.getId()))
                .andExpect(jsonPath("$.filas.length()").value(3))
                .andExpect(jsonPath("$.filas[0].datos.noControlInventario").value("0664-A"))
                .andExpect(jsonPath("$.filas[0].datos.estado").value("BUENO"))
                .andExpect(jsonPath("$.filas[0].datos.cuentaContableId").value(cuenta("1.2.4.1.1")))
                .andExpect(jsonPath("$.filas[1].datos.cuentaContableId").value(cuenta("1.2.4.1.3")))
                .andExpect(jsonPath("$.filas[2].datos.cuentaContableId").doesNotExist())
                .andExpect(jsonPath("$.omitidas.length()").value(1))
                .andExpect(jsonPath("$.omitidas[0].motivo", Matchers.containsString("repetido en el archivo")));
        assertThat(jdbc.sql("SELECT count(*) FROM bien_mueble").query(Long.class).single()).isZero();
    }

    @Test
    void confirmarCreaLosBienesConSuAltaYOmiteLosExistentes() throws Exception {
        // Analiza, asigna área y cuenta a lo que falte (como en la vista previa) y confirma
        String analisis = mvc.perform(multipart("/api/importaciones/muebles/analizar").file(excel())
                .header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andReturn().getResponse().getContentAsString();
        String confirmar = cuerpoConfirmar(analisis, regiduria.getId(), cuenta("1.2.4.1.9"));

        mvc.perform(post("/api/importaciones/muebles/confirmar").contentType(MediaType.APPLICATION_JSON)
                .content(confirmar).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creados").value(3))
                .andExpect(jsonPath("$.omitidas.length()").value(0));

        // El escritorio sin factura se deprecia desde su fecha de resguardo
        MvcResult r = mvc.perform(get("/api/bienes/muebles").param("q", "0664-A")
                .header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(jsonPath("$.contenido[0].area.id").value(regiduria.getId()))
                .andExpect(jsonPath("$.contenido[0].depreciacion.origenFechaBase").value("RESGUARDO"))
                .andExpect(jsonPath("$.contenido[0].depreciacion.fechaBase").value("2026-09-04"))
                .andExpect(jsonPath("$.contenido[0].depreciacion.motivo").doesNotExist())
                .andReturn();
        long id = ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.contenido[0].id")).longValue();
        mvc.perform(get("/api/bienes/muebles/" + id + "/historial").header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(jsonPath("$[0].accion").value("ALTA"))
                .andExpect(jsonPath("$[0].descripcion").value("Alta por importación de Excel (Formato.xlsx)"));

        // Volver a cargar el mismo archivo: todo sale como "ya existe"
        mvc.perform(multipart("/api/importaciones/muebles/analizar").file(excel())
                .header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(jsonPath("$.filas.length()").value(0))
                .andExpect(jsonPath("$.omitidas[?(@.motivo == 'Ya existe en el sistema')]", Matchers.hasSize(4))); // incluye el 0535-C repetido
        // Y si alguien confirma de nuevo la vista previa vieja, no se duplica nada
        mvc.perform(post("/api/importaciones/muebles/confirmar").contentType(MediaType.APPLICATION_JSON)
                .content(confirmar).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(jsonPath("$.creados").value(0))
                .andExpect(jsonPath("$.omitidas.length()").value(3));
        assertThat(jdbc.sql("SELECT count(*) FROM bien_mueble").query(Long.class).single()).isEqualTo(3);
    }

    @Test
    void siUnaFilaEsInvalidaNoSeGuardaNinguna() throws Exception {
        String analisis = mvc.perform(multipart("/api/importaciones/muebles/analizar").file(excel())
                .header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andReturn().getResponse().getContentAsString();
        // La última fila se queda con una cuenta de vehículos: el backend la rechaza y revierte todo
        String confirmar = cuerpoConfirmar(analisis, regiduria.getId(), cuenta("1.2.4.4.1"));
        mvc.perform(post("/api/importaciones/muebles/confirmar").contentType(MediaType.APPLICATION_JSON)
                .content(confirmar).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje", Matchers.containsString("No se cargó ningún bien")));
        assertThat(jdbc.sql("SELECT count(*) FROM bien_mueble").query(Long.class).single()).isZero();
    }

    @Test
    void soloPatrimonioCargaYLosArchivosAjenosSeRechazan() throws Exception {
        mvc.perform(multipart("/api/importaciones/muebles/analizar").file(excel())
                .header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/importaciones/muebles/analizar")
                .file(new MockMultipartFile("archivo", "foto.png", "image/png", new byte[] { 1, 2, 3 }))
                .header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje", Matchers.containsString("Excel")));
        mvc.perform(multipart("/api/importaciones/muebles/analizar")
                .file(new MockMultipartFile("archivo", "roto.xlsx", "application/octet-stream", "hola".getBytes()))
                .header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isBadRequest());
    }

    // ---------- Utilidades ----------

    /** Arma el cuerpo de "confirmar" con las filas analizadas; a las que no tienen cuenta les pone la dada. */
    @SuppressWarnings("unchecked")
    private String cuerpoConfirmar(String analisisJson, long areaId, long cuentaPorDefecto) throws Exception {
        Map<String, Object> analisis = JSON.readValue(analisisJson, Map.class);
        List<Map<String, Object>> filas = (List<Map<String, Object>>) analisis.get("filas");
        List<Map<String, Object>> salida = filas.stream().map(f -> {
            Map<String, Object> datos = (Map<String, Object>) f.get("datos");
            datos.put("areaId", areaId);
            datos.putIfAbsent("cuentaContableId", null);
            if (datos.get("cuentaContableId") == null) {
                datos.put("cuentaContableId", cuentaPorDefecto);
            }
            return Map.<String, Object>of("fila", f.get("fila"), "datos", datos);
        }).toList();
        return JSON.writeValueAsString(Map.of("areaId", areaId, "archivo", analisis.get("archivo"), "filas", salida));
    }

    private long cuenta(String clave) {
        return jdbc.sql("SELECT id FROM cuenta_contable WHERE clave = ?").param(clave).query(Long.class).single();
    }

    private String auth(String correo) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\":\"%s\",\"password\":\"%s\"}".formatted(correo, PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        return "Bearer " + JsonPath.read(r.getResponse().getContentAsString(), "$.token");
    }

    private Area area(String nombre, DireccionGeneral dg) {
        Area a = new Area();
        a.setNombre(nombre);
        a.setNombreCargo("Titular " + nombre);
        a.setDireccionGeneral(dg);
        return areas.save(a);
    }

    private void usuario(String correo, RolNombre rol) {
        Usuario u = new Usuario();
        u.setNombre("Prueba");
        u.setApellidoPaterno(rol.name());
        u.setCorreo(correo);
        u.setPasswordHash(encoder.encode(PASSWORD));
        u.setRol(roles.findByNombre(rol).orElseThrow());
        u.setActivo(true);
        usuarios.save(u);
    }
}
