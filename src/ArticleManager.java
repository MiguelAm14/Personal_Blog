import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class ArticleManager {
    private static final Path DATA_PATH = Path.of("articles", "data.json");

    public static List<Article> readArticles() throws IOException {
        if (!Files.exists(DATA_PATH)) return new ArrayList<>();

        String json = Files.readString(DATA_PATH);
        List<Article> list = new ArrayList<>();

        // Partes del array
        String[] sections = json.split("\\},\\s*\\{");
        for (String s : sections) {
            String section = s.replace("[", "").replace("]", "").trim();
            if (!section.startsWith("{"))
                section = "{" + section;
            if (!section.endsWith("}"))
                section = section + "}";

            String id = extract(section, "id");
            String title = extract(section, "title");
            String date = extract(section, "date");
            String content = extract(section, "content");

            list.add(new Article(id, title, date, content));
        }

        return list;
    }

    public static void saveNew(String title, String date, String content) throws IOException {
        List<Article> articles = readArticles();

        int maxId = articles.stream()
                .mapToInt(a -> Integer.parseInt(a.id))
                .max()
                .orElse(0);

        String nuevoId = String.valueOf(maxId + 1);
        Article newArt = new Article(nuevoId, title, date, content);
        articles.add(newArt);
        saveAll(articles);
    }

    public static void update(String id, String title, String date, String content) throws IOException {
        List<Article> list = readArticles();
        for (Article a : list) {
            if (a.id.equals(id)) {
                a.title = title;
                a.date = date;
                a.content = content;
                break;
            }
        }
        saveAll(list);
    }

    public static void remove(String id) throws IOException {
        List<Article> all = readArticles();
        all.removeIf(a -> a.id.equals(id));
        saveAll(all);
    }

    public static Article searchById(String id) throws IOException {
        return readArticles().stream()
                .filter(a -> a.id.equals(id))
                .findFirst()
                .orElse(null);
    }

    private static void saveAll(List<Article> list) throws IOException {
        StringBuilder json = new StringBuilder("[\n");
        for (int i = 0; i < list.size(); i++) {
            Article a = list.get(i);
            json.append("  {\n");
            json.append("    \"id\": \"").append(a.id).append("\",\n");
            json.append("    \"title\": \"").append(escape(a.title)).append("\",\n");
            json.append("    \"date\": \"").append(escape(a.date)).append("\",\n");
            json.append("    \"content\": \"").append(escape(a.content)).append("\"\n");
            json.append("  }");
            if (i < list.size() - 1) json.append(",");
            json.append("\n");
        }
        json.append("]");
        Files.writeString(DATA_PATH, json.toString(), StandardCharsets.UTF_8);
    }

    private static String escape(String s) {
        return s.replace("\"", "\\\"").replace("\n", "\\n");
    }

    private static String extract(String json, String campo) {
        int i = json.indexOf("\"" + campo + "\"");
        if (i == -1) return "";
        int start = json.indexOf("\"", i + campo.length() + 3) + 1;
        int end = json.indexOf("\"", start);
        return json.substring(start, end).replace("\\n", "\n").replace("\\\"", "\"");
    }
}

class Article {
    public String id;
    public String title;
    public String date;
    public String content;
    public Article(String id, String title, String date, String content) {
            this.id = id;
            this.title = title;
            this.date = date;
            this.content = content;
    }
}
