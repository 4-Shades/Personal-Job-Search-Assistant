package jobassistant.infra.discovery;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;

/**
 * Turns listing HTML into plain text with paragraph and line breaks. Scripts, styles and embedded
 * objects are dropped, and nothing is kept as markup, so no HTML reaches the vault or the views.
 */
final class HtmlText {

    private static final Set<String> SKIPPED = Set.of("script", "style", "noscript", "template", "iframe", "object",
            "embed", "svg", "head");
    private static final Set<String> BLOCKS = Set.of("p", "div", "section", "article", "header", "footer", "ul", "ol",
            "table", "blockquote", "pre", "h1", "h2", "h3", "h4", "h5", "h6", "dl", "main", "aside");
    private static final Set<String> LINES = Set.of("br", "li", "tr", "dt", "dd");
    private static final Pattern SPACES = Pattern.compile("[ \\t\\x0B\\f\\u00A0]+");
    private static final Pattern MANY_BREAKS = Pattern.compile("\\n{3,}");

    private HtmlText() {
    }

    static String toText(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        Element body = Jsoup.parseBodyFragment(html).body();
        StringBuilder text = new StringBuilder();
        NodeTraversor.traverse(new NodeVisitor() {
            private int skipping;

            @Override
            public void head(Node node, int depth) {
                if (node instanceof Element element) {
                    String tag = element.normalName().toLowerCase(Locale.ROOT);
                    if (SKIPPED.contains(tag)) {
                        skipping++;
                    } else if (skipping == 0 && BLOCKS.contains(tag)) {
                        text.append("\n\n");
                    } else if (skipping == 0 && LINES.contains(tag)) {
                        text.append('\n');
                    }
                } else if (node instanceof TextNode textNode && skipping == 0) {
                    text.append(textNode.getWholeText());
                }
            }

            @Override
            public void tail(Node node, int depth) {
                if (node instanceof Element element) {
                    String tag = element.normalName().toLowerCase(Locale.ROOT);
                    if (SKIPPED.contains(tag)) {
                        skipping--;
                    } else if (skipping == 0 && BLOCKS.contains(tag)) {
                        text.append("\n\n");
                    }
                }
            }
        }, body);
        StringBuilder lines = new StringBuilder();
        for (String line : text.toString().replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) {
            lines.append(SPACES.matcher(line).replaceAll(" ").strip()).append('\n');
        }
        return MANY_BREAKS.matcher(lines.toString()).replaceAll("\n\n").strip();
    }

    /** One line of text, for titles and names that may hold markup or entities. */
    static String line(String html) {
        return toText(html).replaceAll("\\s+", " ").strip();
    }
}
