package com.backend.domain.board.controller;

import com.backend.domain.board.dto.BoardDto;
import com.backend.domain.board.entity.Board;
import com.backend.domain.board.form.BoardForm;
import com.backend.domain.board.service.BoardService;
import com.backend.domain.post.dto.PostDto;
import com.backend.domain.post.service.PostService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/board")
@RequiredArgsConstructor
public class BoardController {
    private static final int MAX_TITLE_LENGTH = 255;

    private final BoardService boardService;
    private final PostService postService;

    @GetMapping("/list")
    public String list(Model model) {
        model.addAttribute("boards", boardService.findAll().stream().map(BoardDto::from).toList());
        return "board/list";
    }

    @GetMapping("/{boardId}")
    public String detail(@PathVariable long boardId, Model model) {
        Board board = boardService.findById(boardId);
        if (board == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("board", BoardDto.from(board));
        model.addAttribute("posts", postService.findByBoardId(boardId).stream().map(PostDto::from).toList());
        return "board/detail";
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/new")
    public String showNew(Model model) {
        model.addAttribute("boardForm", new BoardForm());
        return "board/new";
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/new")
    public String create(BoardForm boardForm, RedirectAttributes redirectAttributes) {
        String title = boardForm.getTitle();

        String errorMsg = null;
        if (boardForm.getGameId() == null) {
            errorMsg = "게임 ID를 입력해주세요.";
        } else if (title == null || title.isBlank()) {
            errorMsg = "게시판 제목을 입력해주세요.";
        } else if (title.length() > MAX_TITLE_LENGTH) {
            errorMsg = "게시판 제목은 " + MAX_TITLE_LENGTH + "자까지 쓸 수 있습니다.";
        } else if (boardService.existsByGameId(boardForm.getGameId())) {
            errorMsg = "이미 게시판이 있는 게임입니다.";
        }

        if (errorMsg != null) {
            redirectAttributes.addAttribute("errorMsg", errorMsg);
            return "redirect:/board/new";
        }

        Board board = boardService.create(boardForm.getGameId(), boardForm.getTitle());
        return "redirect:/board/" + board.getId();
    }
}
