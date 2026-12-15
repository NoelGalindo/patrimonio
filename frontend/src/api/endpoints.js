import { api, descargarArchivo } from "./client";

// ---------- Autenticación ----------
export const authApi = {
    login: (correo, password) => api("/auth/login", { method: "POST", body: { correo, password } }),
    me: () => api("/auth/me"),
};

// ---------- Catálogos ----------
export const catalogosApi = {
    direcciones: () => api("/catalogos/direcciones"),
    areas: (direccionGeneralId) => api("/catalogos/areas", { params: { direccionGeneralId } }),
    crearDireccion: (body) => api("/admin/direcciones", { method: "POST", body }),
    editarDireccion: (id, body) => api(`/admin/direcciones/${id}`, { method: "PUT", body }),
    eliminarDireccion: (id) => api(`/admin/direcciones/${id}`, { method: "DELETE" }),
    crearArea: (body) => api("/admin/areas", { method: "POST", body }),
    editarArea: (id, body) => api(`/admin/areas/${id}`, { method: "PUT", body }),
    eliminarArea: (id) => api(`/admin/areas/${id}`, { method: "DELETE" }),
};

// ---------- Bienes (tipo: "muebles" | "inmuebles" | "vehiculos") ----------
export const bienesApi = {
    listar: (tipo, params) => api(`/bienes/${tipo}`, { params }),
    obtener: (tipo, id) => api(`/bienes/${tipo}/${id}`),
    crear: (tipo, body) => api(`/bienes/${tipo}`, { method: "POST", body }),
    actualizar: (tipo, id, body) => api(`/bienes/${tipo}/${id}`, { method: "PUT", body }),
    darDeBaja: (tipo, id) => api(`/bienes/${tipo}/${id}`, { method: "DELETE" }),
    depreciacion: (tipo, id) => api(`/bienes/${tipo}/${id}/depreciacion`),
    /** Alta de bien mueble con su foto (obligatoria). */
    crearMueble: (datos, foto) => {
        const cuerpo = new FormData();
        cuerpo.append("datos", new Blob([JSON.stringify(datos)], { type: "application/json" }));
        cuerpo.append("foto", foto);
        return api("/bienes/muebles", { method: "POST", body: cuerpo });
    },
    /** Sube o reemplaza la foto (muebles) o el PDF (inmuebles y vehículos). campo: "foto" | "documento". */
    subirArchivo: (tipo, id, campo, archivo) => {
        const cuerpo = new FormData();
        cuerpo.append("archivo", archivo);
        return api(`/bienes/${tipo}/${id}/${campo}`, { method: "POST", body: cuerpo });
    },
    /** Abre el archivo (foto o PDF) en otra pestaña del navegador. */
    abrirArchivo: async (tipo, id, campo) => {
        // La pestaña se abre en el mismo clic (si se abre después del fetch, el navegador la bloquea)
        const ventana = window.open("", "_blank");
        try {
            const blob = await api(`/bienes/${tipo}/${id}/${campo}`, { blob: true });
            const url = URL.createObjectURL(blob);
            if (ventana) ventana.location.href = url;
            else window.location.href = url;
            setTimeout(() => URL.revokeObjectURL(url), 60000);
        } catch (e) {
            ventana?.close();
            throw e;
        }
    },
    // Solo ADMINISTRADOR, y solo bienes dados de baja
    eliminarDefinitivamente: (tipo, id, justificacion) =>
        api(`/bienes/${tipo}/${id}/eliminar`, { method: "POST", body: { justificacion } }),
};

// ---------- Carga de inventario desde Excel (solo PATRIMONIO) ----------
export const importacionApi = {
    analizar: (archivo) => {
        const datos = new FormData();
        datos.append("archivo", archivo);
        return api("/importaciones/muebles/analizar", { method: "POST", body: datos });
    },
    confirmar: (body) => api("/importaciones/muebles/confirmar", { method: "POST", body }),
};

// ---------- Bitácora de bienes eliminados (solo ADMINISTRADOR) ----------
export const eliminadosApi = {
    listar: () => api("/admin/bienes-eliminados"),
    historial: (id) => api(`/admin/bienes-eliminados/${id}/historial`),
};

// ---------- Cuentas contables CONAC (edición solo ADMINISTRADOR) ----------
export const cuentasContablesApi = {
    asignables: (tipoBien) => api("/catalogos/cuentas-contables", { params: { tipoBien } }),
    listarTodas: () => api("/admin/cuentas-contables"),
    crear: (body) => api("/admin/cuentas-contables", { method: "POST", body }),
    actualizar: (id, body) => api(`/admin/cuentas-contables/${id}`, { method: "PUT", body }),
};

// ---------- Reportes ----------
export const reportesApi = {
    depreciacion: (anio) => api("/reportes/depreciacion", { params: { anio } }),
};

// ---------- Usuarios (solo ADMINISTRADOR) ----------
export const usuariosApi = {
    listar: (params) => api("/admin/usuarios", { params }),
    crear: (body) => api("/admin/usuarios", { method: "POST", body }),
    editar: (id, body) => api(`/admin/usuarios/${id}`, { method: "PUT", body }),
    cambiarActivo: (id, activo) => api(`/admin/usuarios/${id}/activo`, { method: "PATCH", body: { activo } }),
    cambiarPassword: (id, password) =>
        api(`/admin/usuarios/${id}/password`, { method: "PATCH", body: { password } }),
};

// ---------- Traspasos ----------
export const traspasosApi = {
    listar: (params) => api("/traspasos", { params }),
    obtener: (id) => api(`/traspasos/${id}`),
    solicitar: (body) => api("/traspasos", { method: "POST", body }),
    cancelar: (id) => api(`/traspasos/${id}/cancelar`, { method: "PATCH" }),
    autorizar: (id, comentario) => api(`/traspasos/${id}/autorizar`, { method: "PATCH", body: { comentario } }),
    rechazar: (id, comentario) => api(`/traspasos/${id}/rechazar`, { method: "PATCH", body: { comentario } }),
    descargarVale: (t) =>
        descargarArchivo(`/traspasos/${t.id}/vale.pdf`, `vale-traspaso-${t.anioFolio}-${String(t.folio).padStart(3, "0")}.pdf`),
};

// ---------- Parámetros del sistema (solo ADMINISTRADOR) ----------
export const parametrosApi = {
    listar: () => api("/admin/parametros"),
    guardar: (lista) => api("/admin/parametros", { method: "PUT", body: lista }),
};
