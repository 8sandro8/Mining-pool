import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Calcula y valida el hash de una trama.
 *
 * El servidor y los clientes usan esta misma clase, asi que el hash se calcula
 * siempre igual en los dos lados.
 */
public final class HashCalculator {

    /** Algoritmo del hash. El enunciado deja elegir entre MD5 y SHA; usamos MD5. */
    private static final String ALGORITHM = "MD5";

    /** Digitos hexadecimales en minuscula, para pasar el digest a texto. */
    private static final String HEX_DIGITS = "0123456789abcdef";

    private HashCalculator() {
        // Clase de utilidades: no se instancia.
    }

    /**
     * Devuelve el hash del numero puesto delante de la trama, en hexadecimal en minuscula.
     *
     * @param numero numero candidato, se escribe con tres digitos (por ejemplo 7 -&gt; "007")
     * @param trama   texto con las operaciones de la ronda
     * @return el hash en hexadecimal en minuscula
     * @throws IllegalArgumentException si la trama es null
     * @throws IllegalStateException    si el algoritmo no esta disponible
     */
    public static String calculate(int numero, String trama) {
        if (trama == null) {
            throw new IllegalArgumentException("La trama no puede ser null");
        }

        MessageDigest digest;
        try {
            // Se crea en cada llamada: MessageDigest no se puede compartir entre hilos.
            digest = MessageDigest.getInstance(ALGORITHM);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("El algoritmo " + ALGORITHM + " no esta disponible", e);
        }

        String entrada = String.format("%03d", numero) + trama;
        byte[] resumen = digest.digest(entrada.getBytes(StandardCharsets.UTF_8));

        StringBuilder hex = new StringBuilder(resumen.length * 2);
        for (byte b : resumen) {
            hex.append(HEX_DIGITS.charAt((b >> 4) & 0x0F));
            hex.append(HEX_DIGITS.charAt(b & 0x0F));
        }
        return hex.toString();
    }

    /**
     * Indica si el numero es una solucion valida para la dificultad pedida.
     *
     * @param numero numero candidato
     * @param trama   texto con las operaciones de la ronda
     * @param ceros   cuantos ceros iniciales debe tener el hash
     * @return true si el hash empieza por esa cantidad de ceros
     * @throws IllegalArgumentException si la trama es null o los ceros son negativos
     * @throws IllegalStateException    si el algoritmo no esta disponible
     */
    public static boolean validate(int numero, String trama, int ceros) {
        if (ceros < 0) {
            throw new IllegalArgumentException("Los ceros no pueden ser negativos");
        }
        String hash = calculate(numero, trama);
        if (hash.length() < ceros) {
            return false;
        }
        for (int i = 0; i < ceros; i++) {
            if (hash.charAt(i) != '0') {
                return false;
            }
        }
        return true;
    }
}
