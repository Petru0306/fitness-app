package com.odyssey.fitnessapp.connector;

import org.springframework.web.util.HtmlUtils;

import java.util.Set;

/** The page where the user signs in and picks what the AI app may do. No scripts, no outside files. */
final class ConsentPage {

    private static final String SHELL = """
            <!DOCTYPE html>
            <html lang="ro">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <meta name="robots" content="noindex">
            <title>Odyssey</title>
            <style>
            *{box-sizing:border-box}
            body{margin:0;background:#0a0e14;color:#e9edf2;font:16px/1.5 system-ui,sans-serif}
            main{max-width:440px;margin:0 auto;padding:32px 16px 48px}
            .brand{color:#c9a24a;font-size:13px;letter-spacing:.14em;margin:0 0 8px}
            h1{font-size:24px;line-height:1.25;margin:0 0 8px}
            h2{font-size:16px;margin:24px 0 8px}
            p{margin:0 0 12px}
            .soft{color:#9aa5b3;font-size:14px}
            .error{border:1px solid #c4574e;border-radius:12px;padding:12px 16px;margin:16px 0}
            label.field{display:block;margin-top:16px;font-size:14px;color:#9aa5b3}
            input[type=email],input[type=password]{display:block;width:100%;margin-top:4px;padding:12px 16px;font:inherit;color:#e9edf2;background:#121820;border:1px solid #3b4653;border-radius:12px}
            .choice{display:flex;gap:12px;align-items:flex-start;padding:12px 16px;margin-top:8px;background:#121820;border:1px solid #232c37;border-radius:12px}
            .choice input{width:20px;height:20px;margin:2px 0 0;flex:none;accent-color:#c9a24a}
            .choice small{display:block;color:#9aa5b3;font-size:14px}
            button{display:block;width:100%;min-height:48px;margin-top:12px;font:inherit;font-weight:600;border-radius:24px;border:1px solid #3b4653;background:none;color:#e9edf2;cursor:pointer}
            button.primary{margin-top:24px;background:#c9a24a;border-color:#c9a24a;color:#0a0e14}
            :focus-visible{outline:2px solid #7fa3c4;outline-offset:2px}
            </style>
            </head>
            <body><main>
            <p class="brand">ODYSSEY</p>
            {{content}}
            </main></body>
            </html>
            """;

    private ConsentPage() {
    }

    static String render(OAuthController.AuthorizationRequest request, String email, Set<ConnectorScope> chosen, String error) {
        ConnectorClient client = request.client();
        String app = client.displayName();
        StringBuilder html = new StringBuilder();
        html.append("<h1>Conectezi ").append(app).append(" la Odyssey?</h1>")
                .append("<p class=\"soft\">Continuă doar dacă tu ai pornit conectarea din ").append(app).append(".</p>");
        if (error != null) {
            html.append("<p class=\"error\" role=\"alert\">").append(escape(error)).append("</p>");
        }
        html.append("<form method=\"post\" action=\"/oauth/authorize\">");
        hidden(html, "response_type", "code");
        hidden(html, "client_id", client.clientId());
        hidden(html, "redirect_uri", client.redirectUri());
        hidden(html, "code_challenge", request.codeChallenge());
        hidden(html, "code_challenge_method", "S256");
        hidden(html, "scope", ConnectorScope.join(request.scopes()));
        if (request.state() != null) {
            hidden(html, "state", request.state());
        }

        html.append("<h2>Ce poate face</h2>");
        choice(html, null, true, "Vede antrenamentele", "Antrenamente, recorduri, rutine, splituri și biblioteca de exerciții.");
        if (request.scopes().contains(ConnectorScope.PLANS_WRITE)) {
            choice(html, ConnectorScope.PLANS_WRITE, chosen.contains(ConnectorScope.PLANS_WRITE), "Adaugă rutine și splituri noi",
                    "Nu le poate schimba sau șterge pe cele existente.");
        }
        if (request.scopes().contains(ConnectorScope.NUTRITION_READ)) {
            choice(html, ConnectorScope.NUTRITION_READ, chosen.contains(ConnectorScope.NUTRITION_READ), "Vede nutriția și greutatea",
                    "Totalurile zilnice, țintele și greutatea corporală.");
        }
        html.append("<p class=\"soft\" style=\"margin-top:12px\">Ce citește ").append(app).append(" ajunge la ").append(client.company())
                .append(", ca parte din conversație. Pozele, zonele de menajat și datele contului nu sunt accesibile.</p>");

        html.append("<h2>Contul tău Odyssey</h2>")
                .append("<label class=\"field\">Email<input type=\"email\" name=\"email\" required autocomplete=\"username\" value=\"")
                .append(escape(email)).append("\"></label>")
                .append("<label class=\"field\">Parolă<input type=\"password\" name=\"password\" required autocomplete=\"current-password\"></label>")
                .append("<p class=\"soft\" style=\"margin-top:8px\">").append(app).append(" nu vede parola.</p>")
                .append("<button class=\"primary\" name=\"decision\" value=\"allow\">Conectează</button>")
                .append("<button name=\"decision\" value=\"deny\" formnovalidate>Renunță</button>")
                .append("</form><p class=\"soft\" style=\"margin-top:16px\">Poți opri accesul oricând din aplicație: Profil → Aplicații conectate.</p>");
        return SHELL.replace("{{content}}", html);
    }

    static String renderUnknownApp() {
        return SHELL.replace("{{content}}", "<h1>Aplicație necunoscută</h1><p>La Odyssey se pot conecta doar Claude și ChatGPT. "
                + "Dacă ai ajuns aici dintr-un link primit, închide pagina.</p>");
    }

    private static void hidden(StringBuilder html, String name, String value) {
        html.append("<input type=\"hidden\" name=\"").append(name).append("\" value=\"").append(escape(value)).append("\">");
    }

    /** {@code scope} null: always included, shown ticked and fixed. */
    private static void choice(StringBuilder html, ConnectorScope scope, boolean checked, String title, String note) {
        html.append("<label class=\"choice\"><input type=\"checkbox\"");
        if (scope != null) {
            html.append(" name=\"grant\" value=\"").append(scope.value()).append("\"");
        } else {
            html.append(" disabled");
        }
        if (checked) {
            html.append(" checked");
        }
        html.append("><span>").append(title).append("<small>").append(note).append("</small></span></label>");
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }
}
