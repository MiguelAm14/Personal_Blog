import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Base64;

public class Blog {
    public static void main(String[] args) {
        try {
            // Create an HttpServer instance
            HttpServer server = HttpServer.create(new InetSocketAddress(8000), 0);

            // Create a context for a specific path and set the handler
            server.createContext("/", new HomeHandler());
            server.createContext("/article", new ArticleHandler());
            server.createContext("/admin", new AdminHandler());
            server.createContext("/admin/edit", new EditHandler());
            server.createContext("/admin/delete", new DeleteHandler());
            server.createContext("/new", new NewHandler());
            server.createContext("/static/style.css", new StyleHandler());

            // Start the server
            server.setExecutor(null); // Use the default executor
            server.start();
            System.out.println("Server is running on port 8000");
        } catch (IOException e) {
            System.out.println("Error starting the server: " + e.getMessage());
        }
    }

    // Define a custom HttpHandler
    static class HomeHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            List<Article> articles = ArticleManager.readArticles();
            StringBuilder htmlArticles = new StringBuilder();

            htmlArticles.append("<div class=\"articles\">"); // Abre el contenedor

            for (Article a : articles) {
                htmlArticles.append("<p>")
                        .append("<a href=\"/article?id=").append(a.id).append("\">")
                        .append(a.title)
                        .append(" - ").append(a.date)
                        .append("</a>")
                        .append("</p>");
            }

            htmlArticles.append("</div>"); // Cierra el contenedor

            String template = Files.readString(Path.of("templates/home.html"));
            String finalHtml = template.replace("<!--ARTICLES-->", htmlArticles.toString());

            // Send to the client
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, finalHtml.getBytes().length);
            OutputStream os = exchange.getResponseBody();
            os.write(finalHtml.getBytes());
            os.close();
        }
    }

    static class ArticleHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String query = exchange.getRequestURI().getQuery();
            Map<String, String> params = parseQuery(query);
            String id = params.get("id");

            if (id == null || id.isEmpty()) {
                String errorMessage = "400 Bad Request: Missing 'id' parameter";
                byte[] errorBytes = errorMessage.getBytes("UTF-8");
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                exchange.sendResponseHeaders(400, errorBytes.length);
                OutputStream os = exchange.getResponseBody();
                os.write(errorBytes);
                os.close();
                return;
            }

            Article article = ArticleManager.searchById(id);
            if (article == null) {
                String errorMessage = "404 Not Found: Article with id " + id + " not found";
                byte[] errorBytes = errorMessage.getBytes("UTF-8");
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                exchange.sendResponseHeaders(404, errorBytes.length);
                OutputStream os = exchange.getResponseBody();
                os.write(errorBytes);
                os.close();
                return;
            }

            String template = Files.readString(Path.of("templates/article.html"));
            String html = template
                    .replace("<!--TITLE-->", article.title)
                    .replace("<!--DATE-->", article.date)
                    .replace("<!--CONTENT-->", article.content);

            // Send to the client
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, html.getBytes().length);
            OutputStream os = exchange.getResponseBody();
            os.write(html.getBytes());
            os.close();
        }
    }

    static class AdminHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            // Check for Basic Authentication
            String expected = "admin:1234";
            String encoded = Base64.getEncoder().encodeToString(expected.getBytes());

            List<String> authHeaders = exchange.getRequestHeaders().get("Authorization");
            if (authHeaders == null || authHeaders.isEmpty() || !authHeaders.get(0).equals("Basic " + encoded)) {
                exchange.getResponseHeaders().set("WWW-Authenticate", "Basic realm=\"Admin\"");
                String response = "401 Unauthorized";
                exchange.sendResponseHeaders(401, response.length());
                exchange.getResponseBody().write(response.getBytes());
                exchange.close();
                return;
            }

            List<Article> articles = ArticleManager.readArticles();
            StringBuilder htmlArticles = new StringBuilder();

            for (Article a : articles) {
                htmlArticles.append("<p>")
                        .append("<span>").append(a.title).append(" - ").append(a.date).append("</span>")
                        .append(" | <a href=\"/admin/edit?id=").append(a.id).append("\">Editar</a>")
                        .append(" | <a href=\"/admin/delete?id=").append(a.id).append("\">Eliminar</a>")
                        .append("</p>");
            }

            String template = Files.readString(Path.of("templates/admin.html"));
            String finalHtml = template.replace("<!--ARTICLES-->", htmlArticles.toString());

            // Send to the client
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, finalHtml.getBytes().length);
            OutputStream os = exchange.getResponseBody();
            os.write(finalHtml.getBytes());
            os.close();
        }
    }

    static class DeleteHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String query = exchange.getRequestURI().getQuery();
            Map<String, String> params = Blog.parseQuery(query);
            String id = params.get("id");

            if (id == null || id.isEmpty()) {
                String errorMessage = "400 Bad Request: Missing 'id' parameter";
                byte[] errorBytes = errorMessage.getBytes("UTF-8");
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                exchange.sendResponseHeaders(400, errorBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(errorBytes);
                }
                return;
            }

            ArticleManager.remove(id);  // Elimina el artículo

            // Redirigir de regreso al panel admin
            exchange.getResponseHeaders().add("Location", "/admin");
            exchange.sendResponseHeaders(302, -1); // Redirección sin cuerpo
        }
    }

    static class EditHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            String query = exchange.getRequestURI().getQuery();
            Map<String, String> params = Blog.parseQuery(query);
            String id = params.get("id");

            if (id == null || id.isEmpty()) {
                String errorMessage = "400 Bad Request: Missing 'id' parameter";
                byte[] errorBytes = errorMessage.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                exchange.sendResponseHeaders(400, errorBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(errorBytes);
                }
                return;
            }

            if ("GET".equalsIgnoreCase(method)) {
                Article article = ArticleManager.searchById(id);
                if (article == null) {
                    String errorMessage = "404 Not Found: Article with id " + id + " not found";
                    byte[] errorBytes = errorMessage.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                    exchange.sendResponseHeaders(404, errorBytes.length);
                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(errorBytes);
                    }
                    return;
                }

                String template = Files.readString(Path.of("templates/edit.html"));
                String html = template
                        .replace("<!--ID-->", article.id)
                        .replace("<!--TITLE-->", article.title)
                        .replace("<!--DATE-->", article.date)
                        .replace("<!--CONTENT-->", article.content);

                exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
                exchange.sendResponseHeaders(200, html.getBytes().length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(html.getBytes());
                }
            } else if ("POST".equalsIgnoreCase(method)) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8));
                String formData = reader.readLine();
                Map<String, String> postParams = Blog.parseQuery(formData);

                String title = postParams.getOrDefault("title", "");
                String date = postParams.getOrDefault("date", "");
                String content = postParams.getOrDefault("content", "");

                ArticleManager.update(id, title, date, content);

                exchange.getResponseHeaders().set("Location", "/admin");
                exchange.sendResponseHeaders(302, -1); // Redirección sin cuerpo
            }
        }
    }

    static class NewHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                // 1. Leer los datos del formulario
                InputStreamReader isr = new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8);
                BufferedReader br = new BufferedReader(isr);
                String formData = br.readLine(); // e.g. title=Hola&date=2025-07-11&content=Este+es+el+contenido
                Map<String, String> params = parseQuery(formData);

                String title = params.getOrDefault("title", "").trim();
                String date = params.getOrDefault("date", "").trim();
                String content = params.getOrDefault("content", "").trim();

                // 2. Guardar si todos los campos están presentes
                if (!title.isEmpty() && !date.isEmpty() && !content.isEmpty()) {
                    ArticleManager.saveNew(title, date, content);
                }

                // 3. Redirigir al home
                exchange.getResponseHeaders().add("Location", "/");
                exchange.sendResponseHeaders(302, -1); // Redirección
            } else {
                // 4. Si es GET, mostrar el formulario (el HTML que ya tienes)
                String html = Files.readString(Path.of("templates/new.html"));
                exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
                exchange.sendResponseHeaders(200, html.getBytes().length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(html.getBytes());
                }
            }
        }
    }

    static class StyleHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String filePath = "static/style.css";
            File file = new File(filePath);
            if (file.exists() && file.isFile()) {
                // Read the file content
                byte[] response = Files.readAllBytes(file.toPath());
                exchange.getResponseHeaders().set("Content-Type", "text/css");
                exchange.sendResponseHeaders(200, response.length);
                OutputStream os = exchange.getResponseBody();
                os.write(response);
                os.close();
            } else {
                String errorMessage = "404 Not Found: " + filePath;
                byte[] errorBytes = errorMessage.getBytes("UTF-8");
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                exchange.sendResponseHeaders(404, errorBytes.length);
                OutputStream os = exchange.getResponseBody();
                os.write(errorBytes);
                os.close();
            }
        }
    }

    // Move the ReadFile method here
    public static void readFile(HttpExchange exchange, String filePath) throws IOException {
        File file = new File(filePath);
        if (file.exists() && file.isFile()) {
            // Read the file content
            byte[] response = Files.readAllBytes(file.toPath());
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, response.length);
            OutputStream os = exchange.getResponseBody();
            os.write(response);
            os.close();
        } else {
            String errorMessage = "404 Not Found: " + filePath;
            byte[] errorBytes = errorMessage.getBytes("UTF-8");
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            exchange.sendResponseHeaders(404, errorBytes.length);
            OutputStream os = exchange.getResponseBody();
            os.write(errorBytes);
            os.close();
        }
    }

    public static Map<String, String> parseQuery(String query) {
        Map<String, String> params = new HashMap<>();
        if (query != null) {
            for (String pair : query.split("&")) {
                String[] parts = pair.split("=");
                if (parts.length == 2) {
                    params.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                            URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
                }
            }
        }
        return params;
    }
}

