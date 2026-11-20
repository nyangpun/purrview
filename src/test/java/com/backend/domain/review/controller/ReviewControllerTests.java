package com.backend.domain.review.controller;

import com.backend.domain.game.entity.Game;
import com.backend.domain.game.repository.GameRepository;
import com.backend.domain.member.entity.Member;
import com.backend.domain.member.service.MemberService;
import com.backend.domain.review.service.ReviewService;
import com.backend.global.security.dto.MemberContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ReviewControllerTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private ReviewService reviewService;

	@Autowired
	private GameRepository gameRepository;

	private MemberContext adminContext;
	private MemberContext writerContext;
	private MemberContext otherContext;
	private Game game;

	@BeforeEach
	void setUp() {
		Member admin = memberService.join("reviewadmin", "1234", "reviewadmin@example.com");
		adminContext = new MemberContext(admin, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

		Member writer = memberService.join("reviewwriter", "1234", "reviewwriter@example.com");
		writerContext = new MemberContext(writer, List.of(new SimpleGrantedAuthority("ROLE_USER")));

		Member other = memberService.join("reviewother", "1234", "reviewother@example.com");
		otherContext = new MemberContext(other, List.of(new SimpleGrantedAuthority("ROLE_USER")));

		game = gameRepository.save(Game.builder()
				.appid(990001)
				.name("리뷰 테스트 게임")
				.build());
	}

	private Long writeReview(Long userId) {
		reviewService.writeReview("리뷰 내용", 5, game.getId(), userId);
		return reviewService.findByGameId(game.getId()).get(0).getId();
	}

	@Test
	void writerDeletes() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(post("/review/" + reviewId + "/delete")
						.with(user(writerContext))
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/game/" + game.getId()));

		assertThat(reviewService.findById(reviewId)).isNull();
	}

	@Test
	void adminDeletesOthers() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(post("/review/" + reviewId + "/delete")
						.with(user(adminContext))
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/game/" + game.getId()));

		assertThat(reviewService.findById(reviewId)).isNull();
	}

	@Test
	void adminDeletesNoUserId() throws Exception {
		Long reviewId = writeReview(null);

		mvc.perform(post("/review/" + reviewId + "/delete")
						.with(user(adminContext))
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/game/" + game.getId()));

		assertThat(reviewService.findById(reviewId)).isNull();
	}

	@Test
	void otherUserDenied() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(post("/review/" + reviewId + "/delete")
						.with(user(otherContext))
						.with(csrf()))
				.andExpect(status().isForbidden());

		assertThat(reviewService.findById(reviewId)).isNotNull();
	}

	@Test
	void otherUserDeniedNoUserId() throws Exception {
		Long reviewId = writeReview(null);

		mvc.perform(post("/review/" + reviewId + "/delete")
						.with(user(otherContext))
						.with(csrf()))
				.andExpect(status().isForbidden());

		assertThat(reviewService.findById(reviewId)).isNotNull();
	}

	@Test
	void anonymousToLogin() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(post("/review/" + reviewId + "/delete").with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrlPattern("**/member/login"));

		assertThat(reviewService.findById(reviewId)).isNotNull();
	}

	@Test
	void noTokenForbidden() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(post("/review/" + reviewId + "/delete").with(user(writerContext)))
				.andExpect(status().isForbidden());

		assertThat(reviewService.findById(reviewId)).isNotNull();
	}

	@Test
	void notFound() throws Exception {
		mvc.perform(post("/review/999999/delete")
						.with(user(adminContext))
						.with(csrf()))
				.andExpect(status().isNotFound());
	}

	@Test
	void detailButtonVisibility() throws Exception {
		Long reviewId = writeReview(writerContext.getId());
		String action = "action=\"/review/" + reviewId + "/delete\"";

		mvc.perform(get("/review/" + reviewId).with(user(writerContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(action)))
				.andExpect(content().string(containsString("name=\"_csrf\"")));

		mvc.perform(get("/review/" + reviewId).with(user(adminContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(action)));

		mvc.perform(get("/review/" + reviewId).with(user(otherContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString(action))));

		mvc.perform(get("/review/" + reviewId))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString(action))));
	}

	@Test
	void detailBackLink() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(get("/review/" + reviewId))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("href=\"/review/game/" + game.getId() + "\"")));
	}

	@Test
	void listLinksToDetail() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(get("/review/game/" + game.getId()))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("href=\"/review/" + reviewId + "\"")));
	}
}
