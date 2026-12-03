package com.backend.domain.post.controller;

import com.backend.domain.board.service.BoardService;
import com.backend.domain.post.dto.PostDto;
import com.backend.domain.post.entity.Post;
import com.backend.domain.post.form.PostForm;
import com.backend.domain.post.service.PostService;
import com.backend.global.security.dto.MemberContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/board/{boardId}/post")
@RequiredArgsConstructor
public class PostController {
  private static final int MAX_TITLE_LENGTH = 255;
  private static final int MAX_CONTENT_LENGTH = 2000;

  private final PostService postService;
  private final BoardService boardService;

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/write")
  public String showWrite(@PathVariable Long boardId, Model model) {
    if (boardService.findById(boardId) == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    model.addAttribute("boardId", boardId);
    model.addAttribute("postForm", new PostForm());
    return "post/write";
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/write")
  public String write(@PathVariable Long boardId, PostForm postForm, @AuthenticationPrincipal MemberContext memberContext, RedirectAttributes redirectAttributes) {
    if (boardService.findById(boardId) == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    String content = normalizeContent(postForm.getContent());
    String errorMsg = validate(postForm.getTitle(), content);
    if (errorMsg != null) {
      redirectAttributes.addAttribute("errorMsg", errorMsg);
      return "redirect:/board/" + boardId + "/post/write";
    }

    postService.write(postForm.getTitle(), content, boardId, memberContext.getId());
    return "redirect:/board/" + boardId;
  }

  @GetMapping("/{postId}")
  public String detail(@PathVariable Long boardId, @PathVariable long postId, @AuthenticationPrincipal MemberContext memberContext, Model model) {
    Post post = postService.findById(postId);
    if (post == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    if (!boardId.equals(post.getBoardId())) {
      return "redirect:/board/" + post.getBoardId() + "/post/" + postId;
    }

    model.addAttribute("post", PostDto.from(post));
    model.addAttribute("canModify", isAuthorOrAdmin(memberContext, post));
    return "post/detail";
  }

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/{postId}/modify")
  public String showModify(@PathVariable Long boardId, @PathVariable long postId, @AuthenticationPrincipal MemberContext memberContext, Model model) {
    Post post = postService.findById(postId);
    if (post == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    if (!boardId.equals(post.getBoardId())) {
      return "redirect:/board/" + post.getBoardId() + "/post/" + postId + "/modify";
    }
    if (!isAuthorOrAdmin(memberContext, post)) {
      throw new AccessDeniedException("작성자나 관리자만 수정할 수 있습니다.");
    }

    PostForm postForm = new PostForm();
    postForm.setTitle(post.getTitle());
    postForm.setContent(post.getContent());

    model.addAttribute("boardId", boardId);
    model.addAttribute("postId", postId);
    model.addAttribute("postForm", postForm);
    return "post/modify";
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{postId}/modify")
  public String modify(@PathVariable Long boardId, @PathVariable long postId, PostForm postForm, @AuthenticationPrincipal MemberContext memberContext, RedirectAttributes redirectAttributes) {
    Post post = postService.findById(postId);
    if (post == null || !boardId.equals(post.getBoardId())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    if (!isAuthorOrAdmin(memberContext, post)) {
      throw new AccessDeniedException("작성자나 관리자만 수정할 수 있습니다.");
    }

    String content = normalizeContent(postForm.getContent());
    String errorMsg = validate(postForm.getTitle(), content);
    if (errorMsg != null) {
      redirectAttributes.addAttribute("errorMsg", errorMsg);
      return "redirect:/board/" + boardId + "/post/" + postId + "/modify";
    }

    postService.modify(post, postForm.getTitle(), content);
    return "redirect:/board/" + boardId + "/post/" + postId;
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{postId}/delete")
  public String delete(@PathVariable Long boardId, @PathVariable long postId, @AuthenticationPrincipal MemberContext memberContext) {
    Post post = postService.findById(postId);
    if (post == null || !boardId.equals(post.getBoardId())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    if (!isAuthorOrAdmin(memberContext, post)) {
      throw new AccessDeniedException("작성자나 관리자만 삭제할 수 있습니다.");
    }

    postService.delete(post);
    return "redirect:/board/" + boardId;
  }

  private String normalizeContent(String content) {
    if (content == null) {
      return null;
    }
    return content.replace("\r\n", "\n");
  }

  private String validate(String title, String content) {
    if (title == null || title.isBlank()) {
      return "제목을 입력해주세요.";
    }
    if (title.length() > MAX_TITLE_LENGTH) {
      return "제목은 " + MAX_TITLE_LENGTH + "자까지 쓸 수 있습니다.";
    }
    if (content == null || content.isBlank()) {
      return "내용을 입력해주세요.";
    }
    if (content.length() > MAX_CONTENT_LENGTH) {
      return "내용은 " + MAX_CONTENT_LENGTH + "자까지 쓸 수 있습니다.";
    }
    return null;
  }

  private boolean isAuthorOrAdmin(MemberContext memberContext, Post post) {
    if (memberContext == null) {
      return false;
    }
    return memberContext.getId().equals(post.getUserId())
        || memberContext.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
  }
}
