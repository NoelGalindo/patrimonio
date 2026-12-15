// Textos para mostrar el historial de cambios de un bien.
import { camposDe } from "./tiposBien";
import valorCampo from "./valorCampo";

export const ACCIONES_HISTORIAL = {
    ALTA: { label: "Alta", color: "success" },
    EDICION: { label: "Edición", color: "info" },
    BAJA: { label: "Baja", color: "error" },
    TRASPASO: { label: "Traspaso", color: "secondary" },
};

// Campos comunes que no están en las secciones del formulario
const CAMPOS_EXTRA = {
    area: { name: "area", label: "Área" },
    cuentaContable: { name: "cuentaContable", label: "Cuenta contable" },
    foto: { name: "foto", label: "Fotografía" },
    documento: { name: "documento", label: "Documentación (PDF)" },
    archivos: { name: "archivos", label: "Archivos" },
    // Campos que ya no se capturan (el resguardante es el titular del área), para el historial anterior
    servidorPublico: { name: "servidorPublico", label: "Servidor público (anterior)" },
    cargo: { name: "cargo", label: "Cargo (anterior)" },
};

function definicion(tipo, campo) {
    return CAMPOS_EXTRA[campo] ?? camposDe(tipo).find((c) => c.name === campo) ?? { name: campo, label: campo };
}

export function etiquetaCampo(tipo, campo) {
    return definicion(tipo, campo).label;
}

/** Valor guardado en el historial (texto) con el mismo formato que el resto de la app. */
export function valorHistorial(tipo, campo, valor) {
    if (valor === null || valor === undefined || valor === "") return "(vacío)";
    const c = definicion(tipo, campo);
    return valorCampo(c, { [c.name]: valor }) || String(valor);
}
