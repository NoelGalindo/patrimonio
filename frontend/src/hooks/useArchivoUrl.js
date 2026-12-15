import { useEffect, useState } from "react";
import { api } from "../api/client";

/**
 * URL local (blob:) de un archivo protegido de la API, como la foto de un bien. Hace falta porque
 * <img src> no puede enviar el token. Pasa `path = null` para no pedir nada. `version` fuerza a
 * volver a pedirlo (p. ej. tras reemplazar la foto).
 */
export default function useArchivoUrl(path, version = 0) {
    const clave = path ? `${path}#${version}` : null;
    const [estado, setEstado] = useState({ clave: null, url: null, error: null });

    useEffect(() => {
        if (!clave) return;
        let vivo = true;
        let url = null;
        api(clave.slice(0, clave.lastIndexOf("#")), { blob: true }).then(
            (blob) => {
                if (!vivo) return;
                url = URL.createObjectURL(blob);
                setEstado({ clave, url, error: null });
            },
            (error) => vivo && setEstado({ clave, url: null, error })
        );
        return () => {
            vivo = false;
            if (url) URL.revokeObjectURL(url);
        };
    }, [clave]);

    const listo = estado.clave === clave;
    return { url: listo ? estado.url : null, error: listo ? estado.error : null, cargando: Boolean(clave) && !listo };
}
