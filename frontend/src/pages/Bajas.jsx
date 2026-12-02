import { useState } from "react";
import { Alert, Box, Button, Card, Tab, Tabs } from "@mui/material";
import DeleteForeverIcon from "@mui/icons-material/DeleteForever";
import useFetch from "../hooks/useFetch";
import useAuth from "../auth/useAuth";
import { ROLES } from "../auth/roles";
import { bienesApi } from "../api/endpoints";
import { CLAVES_TIPO, TIPOS_BIEN, columnasDe } from "../bienes/tiposBien";
import valorCampo from "../bienes/valorCampo";
import Aviso from "../components/Aviso";
import BienesEliminados from "../components/BienesEliminados";
import ConfirmDialog from "../components/ConfirmDialog";
import DetalleBienDialog from "../components/DetalleBienDialog";
import EncabezadoPagina from "../components/EncabezadoPagina";
import TablaResponsiva from "../components/TablaResponsiva";
import { formatoFecha } from "../utils/formato";

const ELIMINADOS = "eliminados";

/**
 * Bienes dados de baja (baja lógica). Para dar de baja se usa el Inventario.
 * Solo el administrador puede eliminarlos definitivamente (con justificación) y ver la bitácora.
 */
export default function Bajas() {
    const { usuario } = useAuth();
    const esAdmin = usuario.rol === ROLES.ADMINISTRADOR;
    const [tipo, setTipo] = useState("muebles");
    const [pagina, setPagina] = useState(0);
    const [detalle, setDetalle] = useState(null);
    const [porEliminar, setPorEliminar] = useState(null);
    const [aviso, setAviso] = useState(null);
    const enEliminados = tipo === ELIMINADOS;
    const def = TIPOS_BIEN[tipo];

    const { data, error, cargando, recargar } = useFetch(enEliminados ? null : `/bienes/${tipo}`, {
        activo: false,
        page: pagina,
        size: 20,
        sort: "actualizadoEn,desc",
    });

    const eliminar = async (justificacion) => {
        await bienesApi.eliminarDefinitivamente(tipo, porEliminar.id, justificacion);
        setDetalle(null);
        recargar();
        setAviso({ tipo: "success", mensaje: `"${porEliminar[def.clave]}" se eliminó definitivamente. Queda constancia en "Eliminados".` });
    };

    return (
        <Box sx={{ display: "flex", flexDirection: "column", gap: 3 }}>
            <EncabezadoPagina
                titulo="Bienes dados de baja"
                descripcion={
                    esAdmin
                        ? "Bienes retirados del inventario activo. Si alguno se capturó por error, puedes eliminarlo definitivamente con una justificación."
                        : "Historial de bienes retirados del inventario activo. Para dar de baja un bien, búscalo en el Inventario."
                }
            />

            <Card>
                <Tabs
                    value={tipo}
                    onChange={(_, t) => {
                        setTipo(t);
                        setPagina(0);
                    }}
                    sx={{ px: { xs: 0, sm: 2 } }}
                >
                    {CLAVES_TIPO.map((t) => (
                        <Tab key={t} value={t} label={TIPOS_BIEN[t].label} sx={{ fontWeight: 700 }} />
                    ))}
                    {esAdmin && <Tab value={ELIMINADOS} label="Eliminados" sx={{ fontWeight: 700, color: "error.main" }} />}
                </Tabs>
            </Card>

            {enEliminados ? (
                <BienesEliminados />
            ) : (
                <>
                    {error && <Alert severity="error">{error.message}</Alert>}
                    <TablaResponsiva
                        columnas={[
                            ...columnasDe(tipo).map((c, i) => ({
                                id: c.name,
                                label: c.label,
                                align: c.type === "money" ? "right" : "left",
                                render: (b) => valorCampo(c, b),
                                principal: i === 0,
                                secundaria: c.name === def.titulo,
                            })),
                            { id: "area", label: "Área", render: (b) => b.area?.nombre },
                            {
                                id: "baja",
                                label: "Fecha de baja",
                                render: (b) => `${formatoFecha(b.actualizadoEn)} · ${b.actualizadoPor?.nombreCompleto ?? "Sin registro"}`,
                            },
                        ]}
                        filas={data?.contenido ?? []}
                        cargando={cargando}
                        onClickFila={setDetalle}
                        textoVacio="No hay bajas registradas."
                        colorEncabezado="rgba(228, 0, 70, 0.03)"
                        paginacion={{
                            count: data?.totalElementos ?? 0,
                            page: pagina,
                            rowsPerPage: 20,
                            onPageChange: (_, p) => setPagina(p),
                        }}
                    />
                    <DetalleBienDialog
                        tipo={tipo}
                        bien={detalle}
                        onClose={() => setDetalle(null)}
                        acciones={
                            esAdmin && (
                                <Button color="error" startIcon={<DeleteForeverIcon />} onClick={() => setPorEliminar(detalle)}>
                                    Eliminar definitivamente
                                </Button>
                            )
                        }
                    />
                </>
            )}

            {porEliminar && (
                <ConfirmDialog
                    key={porEliminar.id}
                    open
                    titulo="Eliminar definitivamente"
                    mensaje={`Se borrará del sistema "${porEliminar[def.clave]} — ${porEliminar[def.titulo]}". Esta acción no se puede deshacer; quedará constancia con tu nombre, la fecha, la justificación y los datos del bien. Úsala solo para registros capturados por error.`}
                    textoConfirmar="Eliminar definitivamente"
                    color="error"
                    comentario="obligatorio"
                    etiquetaComentario="Justificación (mínimo 10 caracteres)"
                    onConfirm={eliminar}
                    onClose={() => setPorEliminar(null)}
                />
            )}

            <Aviso aviso={aviso} onClose={() => setAviso(null)} />
        </Box>
    );
}
