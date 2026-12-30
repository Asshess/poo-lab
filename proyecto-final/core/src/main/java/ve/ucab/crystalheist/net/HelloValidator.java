package ve.ucab.crystalheist.net;

import java.util.Objects;

/**
 * Validación del {@link Hello} sin sockets (doc 15 §7): versión, clave y
 * nombre, en ese orden. El servidor lo usa al recibir el primer mensaje de
 * cada conexión; se prueba en `core` sin transporte.
 *
 * <p>Reglas (doc 15 §7): el nombre se recorta, admite 1–16 caracteres de
 * letras, números, espacio, {@code _} y {@code -}, y se rechazan los
 * caracteres de control. Si el servidor no exige clave,
 * {@code expectedPassword} es la cadena vacía.</p>
 */
public final class HelloValidator {

    /** Longitud máxima del nombre (doc 15 §7). */
    public static final int MAX_NAME_LENGTH = 16;

    private HelloValidator() {
    }

    /**
     * Resultado de validar un {@link Hello}.
     *
     * @param accepted si la conexión se acepta
     * @param error código de error si se rechaza ({@code null} si se acepta)
     * @param name nombre recortado si se acepta ({@code null} si se rechaza)
     */
    public record Result(boolean accepted, ErrorCode error, String name) {

        /**
         * Resultado de conexión aceptada.
         *
         * @param name nombre ya validado y recortado
         */
        public static Result ok(String name) {
            return new Result(true, null, name);
        }

        /**
         * Resultado de conexión rechazada.
         *
         * @param error código que explica el rechazo
         */
        public static Result reject(ErrorCode error) {
            return new Result(false, error, null);
        }
    }

    /**
     * Valida un saludo.
     *
     * @param hello el {@link Hello} recibido
     * @param expectedPassword clave del servidor (vacía si no la exige)
     * @return el veredicto
     */
    public static Result validate(Hello hello, String expectedPassword) {
        Objects.requireNonNull(hello, "hello");
        Objects.requireNonNull(expectedPassword, "expectedPassword");
        if (hello.protocolVersion() != Protocol.VERSION) {
            return Result.reject(ErrorCode.VERSION_INCOMPATIBLE);
        }
        if (!Objects.equals(hello.serverPassword(), expectedPassword)) {
            return Result.reject(ErrorCode.CLAVE_INCORRECTA);
        }
        String name = trimName(hello.name());
        if (!isValidName(name)) {
            return Result.reject(ErrorCode.NOMBRE_INVALIDO);
        }
        return Result.ok(name);
    }

    /** Recorta espacios y tabuladores de los extremos del nombre. */
    private static String trimName(String raw) {
        int start = 0;
        int end = raw.length();
        while (start < end && (raw.charAt(start) == ' ' || raw.charAt(start) == '\t')) {
            start++;
        }
        while (end > start && (raw.charAt(end - 1) == ' ' || raw.charAt(end - 1) == '\t')) {
            end--;
        }
        return raw.substring(start, end);
    }

    /** Letras, números, espacio, {@code _} y {@code -}; nada más (doc 15 §7). */
    private static boolean isValidName(String name) {
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean ok = Character.isLetter(c) || Character.isDigit(c)
                    || c == ' ' || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}
