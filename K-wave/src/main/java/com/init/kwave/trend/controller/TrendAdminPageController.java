package com.init.kwave.trend.controller;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// 유행 아이템 후보 관리 페이지 (정적 HTML 한 장, static/admin/trends.html)
@Hidden
@Controller
public class TrendAdminPageController {

    @GetMapping("/admin/trends")
    public String trends() {
        return "forward:/admin/trends.html";
    }
}
