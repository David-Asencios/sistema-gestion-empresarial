package com.gestioncomercial.backend.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

public final class TextoEnriquecido {
    private static final String MARCA = "<div data-texto-enriquecido=\"true\">";
    private static final Safelist PERMITIDO = new Safelist()
            .addTags("p", "div", "br", "strong", "b", "em", "i", "u", "span", "ul", "ol", "li")
            .addAttributes(":all", "style");
    private static final Map<String, String> COLORES = Map.ofEntries(
            Map.entry("#000000", "#000000"), Map.entry("rgb(0,0,0)", "#000000"),
            Map.entry("#0057a8", "#0057a8"), Map.entry("rgb(0,87,168)", "#0057a8"),
            Map.entry("#b42318", "#b42318"), Map.entry("rgb(180,35,24)", "#b42318"),
            Map.entry("#16665b", "#16665b"), Map.entry("rgb(22,102,91)", "#16665b"),
            Map.entry("#9a6700", "#9a6700"), Map.entry("rgb(154,103,0)", "#9a6700"),
            Map.entry("#595959", "#595959"), Map.entry("rgb(89,89,89)", "#595959"));

    private TextoEnriquecido() {}

    public static boolean tieneFormato(String texto) {
        return texto != null && texto.stripLeading().startsWith(MARCA);
    }

    private static Document limpiarDocumento(String texto) {
        var entrada = Jsoup.parseBodyFragment(texto);
        var contenido = entrada.body().firstElementChild();
        var documento = new Cleaner(PERMITIDO).clean(Jsoup.parseBodyFragment(contenido.html()));
        documento.outputSettings().prettyPrint(false).syntax(Document.OutputSettings.Syntax.xml).escapeMode(org.jsoup.nodes.Entities.EscapeMode.xhtml);
        for (Element elemento : documento.select("[style]")) {
            String estilo = elemento.attr("style").strip().toLowerCase(Locale.ROOT);
            elemento.removeAttr("style");
            for (String declaracion : estilo.split(";")) {
                String[] par = declaracion.split(":", 2);
                if (par.length == 2 && par[0].strip().equals("color")) {
                    String color = COLORES.get(par[1].replaceAll("\\s+", ""));
                    if (color != null) elemento.attr("style", "color: " + color);
                }
            }
        }
        for (Element parrafo : documento.select("p")) {
            if (parrafo.wholeText().replace('\u00a0', ' ').isBlank() && parrafo.select("br,ul,ol,li").isEmpty()) {
                parrafo.appendElement("br");
            }
        }
        return documento;
    }

    public static String normalizar(String texto) {
        if (!tieneFormato(texto)) {
            validarTamano(texto);
            return texto;
        }
        var documento = limpiarDocumento(texto);
        if (documento.body().text().isBlank()) return "";
        String resultado = MARCA + documento.body().html() + "</div>";
        validarTamano(resultado);
        return resultado;
    }

    /** TEXT de MySQL limita bytes, no caracteres; no recortar contenido del usuario. */
    public static void validarTamano(String texto) {
        if (texto != null && texto.getBytes(StandardCharsets.UTF_8).length > 60000) {
            throw new IllegalArgumentException("El texto supera los 60000 bytes UTF-8 permitidos. Divide el contenido.");
        }
    }

    public static String htmlParaPdf(String texto) {
        if (texto == null || texto.isBlank()) return "";
        if (tieneFormato(texto)) return limpiarDocumento(texto).body().html();
        var documento = Document.createShell("");
        documento.outputSettings().prettyPrint(false).syntax(Document.OutputSettings.Syntax.xml).escapeMode(org.jsoup.nodes.Entities.EscapeMode.xhtml);
        for (String linea : texto.split("\\R", -1)) {
            Element parrafo = documento.body().appendElement("p");
            if (linea.isBlank()) parrafo.appendElement("br");
            else parrafo.text(linea);
        }
        return documento.body().html();
    }

    public static int longitudTexto(String texto) {
        if (texto == null) return 0;
        if (!tieneFormato(texto)) return texto.length();
        return limpiarDocumento(texto).body().wholeText().length();
    }
}

