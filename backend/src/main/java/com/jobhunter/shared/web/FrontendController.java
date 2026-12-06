package com.jobhunter.shared.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Frontend React (build em frontend/dist/app, servido em /app). As rotas internas usam hash
 * (/app/#/settings), então basta entregar o index.html para /app e /app/.
 */
@Controller
public class FrontendController {

    @GetMapping({"/app", "/app/"})
    public String app() {
        return "forward:/app/index.html";
    }
}
