package com.backend.domain.review.controller;

import com.backend.domain.game.entity.Game;
import com.backend.domain.game.repository.GameRepository;
import com.backend.domain.game.service.GameService;
import com.backend.domain.review.dto.ReviewDetailDto;
import com.backend.domain.review.entity.Review;
import com.backend.domain.review.form.ReviewForm;
import com.backend.domain.review.service.ReviewService;
import com.backend.domain.search.service.RecentSearchService;
import com.backend.global.security.dto.MemberContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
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

import java.util.List;

@Controller
@RequestMapping("/review")
@RequiredArgsConstructor
public class ReviewController {
    private static final int MAX_CONTENT_LENGTH = 1000;

    private final ReviewService reviewService;
    private final GameService gameService;
    private final GameRepository gameRepository;
    private final RecentSearchService recentSearchService;

    @GetMapping("/list")
    public String getReviews(Model model, @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "25") int size,
                             @RequestParam(required = false) String searchType, @RequestParam(required = false) String keyword,
                             @AuthenticationPrincipal MemberContext memberContext){
        page = Math.max(page, 1);
        if (size < 1) {
            size = 25;
        }
        size = Math.min(size, 100);

        Page<Game> gamePage = this.gameService.getGamePage(page -1, size, searchType, keyword);
        model.addAttribute("gamePage", gamePage);
        model.addAttribute("searchType", searchType);
        model.addAttribute("keyword", keyword);

        if (memberContext != null) {
            if (keyword != null && !keyword.isBlank()) {
                recentSearchService.save(memberContext.getId(), searchType, keyword);
            }
            model.addAttribute("recentSearches", recentSearchService.findRecent(memberContext.getId()));
        }

        return "review/list";
    }

    @GetMapping("/game/{gameId}")
    public String listReviewsByGame(@PathVariable Long gameId, Model model, @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "25") int size) {
        Game game = gameRepository.findById(gameId).orElse(null);
        if (game == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        page = Math.max(page, 1);
        if (size < 1) {
            size = 25;
        }
        size = Math.min(size, 100);

        Page<Review> reviewPage = this.reviewService.getReviewWithPaging(gameId,page -1, size);

        model.addAttribute("game", game);
        model.addAttribute("reviewPage", reviewPage);

        return "review/gameReviews";
    }


    @GetMapping("/{id}")
    public String detail(@PathVariable long id, @AuthenticationPrincipal MemberContext memberContext, Model model){
        Review review = reviewService.findById(id);
        if (review == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("review", ReviewDetailDto.from(review));
        model.addAttribute("canModify", isAuthor(memberContext, review));
        model.addAttribute("canDelete", isAuthorOrAdmin(memberContext, review));
        return "review/detail";
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/write")
    public String showWrite(@RequestParam Long gameId, Model model){
        ReviewForm reviewForm = new ReviewForm();
        reviewForm.setGameId(gameId);
        model.addAttribute("reviewForm", reviewForm);
        return "review/write";
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/write")
    public String write(ReviewForm review, @AuthenticationPrincipal MemberContext memberContext, RedirectAttributes redirectAttributes){
        if (review.getGameId() == null || !gameRepository.existsById(review.getGameId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        String content = normalizeContent(review.getContent());
        String errorMsg = validate(review.getScore(), content);
        if (errorMsg != null) {
            redirectAttributes.addAttribute("gameId", review.getGameId());
            redirectAttributes.addAttribute("errorMsg", errorMsg);
            return "redirect:/review/write";
        }

        reviewService.writeReview(content, review.getScore(), review.getGameId(), memberContext.getId());
        return "redirect:/review/game/" + review.getGameId();
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}/modify")
    public String showModify(@PathVariable long id, @AuthenticationPrincipal MemberContext memberContext, Model model){
        Review review = reviewService.findById(id);
        if (review == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!isAuthor(memberContext, review)) {
            throw new AccessDeniedException("작성자만 수정할 수 있습니다.");
        }

        ReviewForm reviewForm = new ReviewForm();
        reviewForm.setContent(review.getContent());
        reviewForm.setScore(review.getScore());

        model.addAttribute("reviewId", id);
        model.addAttribute("reviewForm", reviewForm);
        return "review/modify";
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{id}/modify")
    public String modify(@PathVariable long id, ReviewForm reviewForm, @AuthenticationPrincipal MemberContext memberContext, RedirectAttributes redirectAttributes){
        Review review = reviewService.findById(id);
        if (review == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!isAuthor(memberContext, review)) {
            throw new AccessDeniedException("작성자만 수정할 수 있습니다.");
        }

        String content = normalizeContent(reviewForm.getContent());
        String errorMsg = validate(reviewForm.getScore(), content);
        if (errorMsg != null) {
            redirectAttributes.addAttribute("errorMsg", errorMsg);
            return "redirect:/review/" + id + "/modify";
        }

        reviewService.modify(review, content, reviewForm.getScore());
        return "redirect:/review/" + id;
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id, @AuthenticationPrincipal MemberContext memberContext){
        Review review = reviewService.findById(id);
        if (review == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!isAuthorOrAdmin(memberContext, review)) {
            throw new AccessDeniedException("작성자나 관리자만 삭제할 수 있습니다.");
        }

        reviewService.delete(review);
        return "redirect:/review/game/" + review.getGameId();
    }

    private String normalizeContent(String content) {
        if (content == null) {
            return null;
        }
        return content.replace("\r\n", "\n");
    }

    private String validate(int score, String content) {
        if (score < 1 || score > 5) {
            return "평점은 1점에서 5점 사이로 입력해주세요.";
        }
        if (content == null || content.isBlank()) {
            return "리뷰 내용을 입력해주세요.";
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            return "리뷰는 " + MAX_CONTENT_LENGTH + "자까지 쓸 수 있습니다.";
        }
        return null;
    }

    private boolean isAuthor(MemberContext memberContext, Review review) {
        return memberContext != null && memberContext.getId().equals(review.getUserId());
    }

    private boolean isAuthorOrAdmin(MemberContext memberContext, Review review) {
        if (memberContext == null) {
            return false;
        }
        return memberContext.getId().equals(review.getUserId())
                || memberContext.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}