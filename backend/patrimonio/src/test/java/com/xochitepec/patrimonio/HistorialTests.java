package com.xochitepec.patrimonio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** Quién creó y modificó cada bien, y el historial de alta, ediciones, bajas y traspasos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class HistorialTests {

    private static final String PASSWORD = "Secreta123";

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired DireccionGeneralRepository direcciones;
    @Autowired AreaRepository areas;
    @Autowired RolRepository roles;
    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;

    Area areaA;
    Area areaB;

    @BeforeEach
    void datos() {
        jdbc.sql("""
                TRUNCATE bien_eliminado_dato, bien_eliminado, bien_historial_cambio, bien_historial, solicitud_traspaso_detalle, solicitud_traspaso,
                         folio_consecutivo, bien_mueble, bien_inmueble, vehiculo, usuario, area, direccion_general
                RESTART IDENTITY CASCADE
                """).update();
        DireccionGeneral dg = new DireccionGeneral();
        dg.setNombre("Presidencia");
        direcciones.save(dg);
        areaA = area("Informática", dg);
        areaB = area("Jurídico", dg);
        usuario("admin@x.mx", "Laura", RolNombre.ADMINISTRADOR, null);
        usuario("patrimonio@x.mx", "Marisol", RolNombre.PATRIMONIO, null);
        usuario("patrimonio2@x.mx", "Rocío", RolNombre.PATRIMONIO, null);
        usuario("usuarioa@x.mx", "Ana", RolNombre.USUARIO, areaA);
        usuario("usuariob@x.mx", "Beto", RolNombre.USUARIO, areaB);
    }

    @Test
    void registraQuienCreaYQuienModificaCampoPorCampo() throws Exception {
        long id = crearMueble("Marisol", "patrimonio@x.mx");
        mvc.perform(get("/api/bienes/muebles/" + id + "/historial").header(HttpHeaders.AUTHORIZATION, auth("usuarioa@x.mx")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].accion").value("ALTA"))
                .andExpect(jsonPath("$[0].usuario.nombreCompleto").value("Marisol PATRIMONIO"));

        // Otra persona corrige costo y descripción
        mvc.perform(put("/api/bienes/muebles/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(mueble("ESCRITORIO EN L", "4500.00")).header(HttpHeaders.AUTHORIZATION, auth("patrimonio2@x.mx")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creadoPor.nombreCompleto").value("Marisol PATRIMONIO"))
                .andExpect(jsonPath("$.actualizadoPor.nombreCompleto").value("Rocío PATRIMONIO"));
        mvc.perform(get("/api/bienes/muebles/" + id + "/historial").header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].accion").value("EDICION"))
                .andExpect(jsonPath("$[0].usuario.nombreCompleto").value("Rocío PATRIMONIO"))
                .andExpect(jsonPath("$[0].cambios.length()").value(2))
                .andExpect(jsonPath("$[0].cambios[?(@.campo == 'descripcion')].anterior").value(Matchers.hasItem("ESCRITORIO")))
                .andExpect(jsonPath("$[0].cambios[?(@.campo == 'descripcion')].nuevo").value(Matchers.hasItem("ESCRITORIO EN L")))
                .andExpect(jsonPath("$[0].cambios[?(@.campo == 'costo')].anterior").value(Matchers.hasItem("4000")))
                .andExpect(jsonPath("$[0].cambios[?(@.campo == 'costo')].nuevo").value(Matchers.hasItem("4500")));

        // Guardar sin cambios (4500 = 4500.00) no deja rastro ni cambia quién modificó
        mvc.perform(put("/api/bienes/muebles/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(mueble("ESCRITORIO EN L", "4500")).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(jsonPath("$.actualizadoPor.nombreCompleto").value("Rocío PATRIMONIO"));
        mvc.perform(get("/api/bienes/muebles/" + id + "/historial").header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void bajaQuedaRegistradaYOtraAreaNoVeElHistorial() throws Exception {
        long id = crearMueble("Marisol", "patrimonio@x.mx");
        mvc.perform(get("/api/bienes/muebles/" + id + "/historial").header(HttpHeaders.AUTHORIZATION, auth("usuariob@x.mx")))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/bienes/muebles/" + id).header(HttpHeaders.AUTHORIZATION, auth("patrimonio2@x.mx")))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/bienes/muebles/" + id + "/historial").header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(jsonPath("$[0].accion").value("BAJA"))
                .andExpect(jsonPath("$[0].usuario.nombreCompleto").value("Rocío PATRIMONIO"));
    }

    @Test
    void traspasoAutorizadoQuedaEnElHistorialDelBien() throws Exception {
        long id = crearMueble("Marisol", "patrimonio@x.mx");
        MvcResult r = mvc.perform(post("/api/traspasos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"bienIds\":[%d],\"areaDestinoId\":%d}".formatted(id, areaB.getId()))
                .header(HttpHeaders.AUTHORIZATION, auth("usuarioa@x.mx")))
                .andExpect(status().isCreated()).andReturn();
        long solicitud = ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.id")).longValue();
        mvc.perform(patch("/api/traspasos/" + solicitud + "/autorizar").header(HttpHeaders.AUTHORIZATION, auth("patrimonio2@x.mx")))
                .andExpect(status().isOk());

        mvc.perform(get("/api/bienes/muebles/" + id + "/historial").header(HttpHeaders.AUTHORIZATION, auth("usuariob@x.mx")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].accion").value("TRASPASO"))
                .andExpect(jsonPath("$[0].descripcion").value("Traspaso autorizado, folio 001/" + java.time.LocalDate.now().getYear()
                        + ": Informática → Jurídico"))
                .andExpect(jsonPath("$[0].cambios[?(@.campo == 'area')].nuevo").value(Matchers.hasItem("Jurídico")))
                .andExpect(jsonPath("$[0].cambios[?(@.campo == 'servidorPublico')].nuevo").value(Matchers.hasItem("Titular Jurídico")));
        mvc.perform(get("/api/bienes/muebles/" + id).header(HttpHeaders.AUTHORIZATION, auth("usuariob@x.mx")))
                .andExpect(jsonPath("$.actualizadoPor.nombreCompleto").value("Rocío PATRIMONIO"));
    }

    @Test
    void soloElAdministradorEliminaBienesDadosDeBajaYQuedaConstancia() throws Exception {
        long id = crearMueble("Marisol", "patrimonio@x.mx");
        String eliminar = "/api/bienes/muebles/" + id + "/eliminar";
        String justificacion = "{\"justificacion\":\"Se capturó dos veces por error; el correcto es ESC-2\"}";

        // Activo: primero hay que darlo de baja
        mvc.perform(post(eliminar).contentType(MediaType.APPLICATION_JSON).content(justificacion)
                .header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(status().isConflict());
        mvc.perform(delete("/api/bienes/muebles/" + id).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isNoContent());
        // Patrimonio no puede eliminar
        mvc.perform(post(eliminar).contentType(MediaType.APPLICATION_JSON).content(justificacion)
                .header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isForbidden());
        // Sin justificación suficiente
        mvc.perform(post(eliminar).contentType(MediaType.APPLICATION_JSON).content("{\"justificacion\":\"error\"}")
                .header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(status().isBadRequest());

        mvc.perform(post(eliminar).contentType(MediaType.APPLICATION_JSON).content(justificacion)
                .header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/bienes/muebles/" + id).header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(status().isNotFound());

        // Constancia: solo la ve el administrador
        mvc.perform(get("/api/admin/bienes-eliminados").header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isForbidden());
        MvcResult r = mvc.perform(get("/api/admin/bienes-eliminados").header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].identificador").value("ESC-1"))
                .andExpect(jsonPath("$[0].descripcion").value("ESCRITORIO"))
                .andExpect(jsonPath("$[0].area").value("Informática"))
                .andExpect(jsonPath("$[0].justificacion").value("Se capturó dos veces por error; el correcto es ESC-2"))
                .andExpect(jsonPath("$[0].eliminadoPor.nombreCompleto").value("Laura ADMINISTRADOR"))
                .andExpect(jsonPath("$[0].creadoPor.nombreCompleto").value("Marisol PATRIMONIO"))
                .andExpect(jsonPath("$[0].datos[?(@.campo == 'costo')].valor").value(Matchers.hasItem("4000")))
                .andReturn();
        long registro = ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$[0].id")).longValue();
        // Su historial se conserva (alta y baja)
        mvc.perform(get("/api/admin/bienes-eliminados/" + registro + "/historial").header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].accion").value("BAJA"));

        // El número de inventario queda libre para capturarlo bien
        crearMueble("Marisol", "patrimonio@x.mx");
    }

    @Test
    void noSeEliminaUnBienQueParticipoEnTraspasos() throws Exception {
        long id = crearMueble("Marisol", "patrimonio@x.mx");
        MvcResult r = mvc.perform(post("/api/traspasos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"bienIds\":[%d],\"areaDestinoId\":%d}".formatted(id, areaB.getId()))
                .header(HttpHeaders.AUTHORIZATION, auth("usuarioa@x.mx")))
                .andExpect(status().isCreated()).andReturn();
        long solicitud = ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.id")).longValue();
        mvc.perform(patch("/api/traspasos/" + solicitud + "/rechazar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"comentario\":\"No procede\"}").header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/bienes/muebles/" + id).header(HttpHeaders.AUTHORIZATION, auth("patrimonio@x.mx")))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/bienes/muebles/" + id + "/eliminar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"justificacion\":\"Prueba de eliminación con traspaso\"}")
                .header(HttpHeaders.AUTHORIZATION, auth("admin@x.mx")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", Matchers.containsString("traspaso")));
    }

    // ---------- Utilidades ----------

    private long crearMueble(String quien, String correo) throws Exception {
        MvcResult r = mvc.perform(post("/api/bienes/muebles").contentType(MediaType.APPLICATION_JSON)
                .content(mueble("ESCRITORIO", "4000")).header(HttpHeaders.AUTHORIZATION, auth(correo)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.creadoPor.nombreCompleto").value(quien + " PATRIMONIO"))
                .andExpect(jsonPath("$.actualizadoPor.nombreCompleto").value(quien + " PATRIMONIO"))
                .andReturn();
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private String mueble(String descripcion, String costo) {
        long cuenta = jdbc.sql("SELECT id FROM cuenta_contable WHERE clave = '1.2.4.1.1'").query(Long.class).single();
        return """
                {"noControlInventario":"ESC-1","descripcion":"%s","costo":%s,"fechaFactura":"2025-02-10",
                 "areaId":%d,"cuentaContableId":%d}
                """.formatted(descripcion, costo, areaA.getId(), cuenta);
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

    private void usuario(String correo, String nombre, RolNombre rol, Area area) {
        Usuario u = new Usuario();
        u.setNombre(nombre);
        u.setApellidoPaterno(rol.name());
        u.setCorreo(correo);
        u.setPasswordHash(encoder.encode(PASSWORD));
        u.setRol(roles.findByNombre(rol).orElseThrow());
        u.setArea(area);
        u.setActivo(true);
        usuarios.save(u);
    }
}
