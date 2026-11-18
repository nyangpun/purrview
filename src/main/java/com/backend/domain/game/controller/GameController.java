package com.backend.domain.game.controller;

import com.backend.domain.game.dto.GameResponseDto;
import com.backend.domain.game.service.GameService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RequiredArgsConstructor
@RequestMapping("/game")
public class GameController {
    private final GameService gameService;

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/sync")
    public String syncFromSteamSpy() {
        gameService.syncAllFromSteamSpy();
        return "redirect:/";
    }
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/filltags")
    public String filltags() {
        gameService.filltags();
        return "redirect:/";
    }

    //임시
    @GetMapping("/list")
    @ResponseBody
    public List<GameResponseDto> getAllGames(){
        return gameService.getAllgames().stream().map(GameResponseDto::from).toList();
    }
}
