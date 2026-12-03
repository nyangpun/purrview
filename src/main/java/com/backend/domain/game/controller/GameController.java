package com.backend.domain.game.controller;

import com.backend.domain.game.service.GameService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@RequestMapping("/game")
public class GameController {
    private final GameService gameService;

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/sync")
    public String syncFromSteamSpy(RedirectAttributes redirectAttributes) {
        gameService.syncAllFromSteamSpy();
        redirectAttributes.addFlashAttribute("adminJobMessage", "게임 동기화 완료");
        return "redirect:/";
    }
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/filltags")
    public String filltags(RedirectAttributes redirectAttributes) {
        gameService.filltags();
        redirectAttributes.addFlashAttribute("adminJobMessage", "태그 채우기 완료");
        return "redirect:/";
    }
}
