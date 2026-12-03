package com.backend.domain.review.controller;

import com.backend.domain.game.entity.Game;
import com.backend.domain.game.repository.GameRepository;
import com.backend.domain.member.entity.Member;
import com.backend.domain.member.service.MemberService;
import com.backend.domain.review.entity.Review;
import com.backend.domain.review.service.ReviewService;
import com.backend.global.security.dto.MemberContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

	private ResultActions postWrite(Object gameId, String score, String content) throws Exception {
		return mvc.perform(post("/review/write")
				.with(user(writerContext))
				.with(csrf())
				.param("gameId", String.valueOf(gameId))
				.param("score", score)
				.param("content", content));
	}

	private void expectWriteError(String score, String content) throws Exception {
		postWrite(game.getId(), score, content)
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", startsWith("/review/write?gameId=" + game.getId() + "&errorMsg=")));

		assertThat(reviewService.findByGameId(game.getId())).isEmpty();
	}

	@Test
	void scoreOutOfRange() throws Exception {
		expectWriteError("0", "리뷰 내용");
		expectWriteError("6", "리뷰 내용");
	}

	@Test
	void scoreEdge() throws Exception {
		postWrite(game.getId(), "1", "리뷰 내용")
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/game/" + game.getId()));
		postWrite(game.getId(), "5", "리뷰 내용")
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/game/" + game.getId()));

		assertThat(reviewService.findByGameId(game.getId())).hasSize(2);
	}

	@Test
	void emptyContent() throws Exception {
		expectWriteError("5", "");
		expectWriteError("5", "   ");
	}

	@Test
	void contentTooLong() throws Exception {
		expectWriteError("5", "가".repeat(1001));
	}

	@Test
	void contentMaxLength() throws Exception {
		postWrite(game.getId(), "5", "가".repeat(1000))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/game/" + game.getId()));

		assertThat(reviewService.findByGameId(game.getId())).hasSize(1);
		assertThat(reviewService.findByGameId(game.getId()).get(0).getContent()).hasSize(1000);
	}

	@Test
	void crlfContentMaxLength() throws Exception {
		postWrite(game.getId(), "5", "가".repeat(499) + "\r\n" + "가".repeat(500))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/game/" + game.getId()));

		assertThat(reviewService.findByGameId(game.getId())).hasSize(1);
		assertThat(reviewService.findByGameId(game.getId()).get(0).getContent())
				.isEqualTo("가".repeat(499) + "\n" + "가".repeat(500));
	}

	@Test
	void writeGameNotFound() throws Exception {
		postWrite(999999, "5", "리뷰 내용")
				.andExpect(status().isNotFound());

		assertThat(reviewService.findByGameId(999999)).isEmpty();
	}

	@Test
	void writeShowsError() throws Exception {
		mvc.perform(get("/review/write")
						.with(user(writerContext))
						.param("gameId", String.valueOf(game.getId()))
						.param("errorMsg", "평점은 1점에서 5점 사이로 입력해주세요."))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("평점은 1점에서 5점 사이로 입력해주세요.")));
	}

	@Test
	void gamePagingFixed() throws Exception {
		mvc.perform(get("/review/game/" + game.getId()).param("page", "0"))
				.andExpect(status().isOk());
		mvc.perform(get("/review/game/" + game.getId()).param("size", "0"))
				.andExpect(status().isOk());

		MvcResult result = mvc.perform(get("/review/game/" + game.getId()).param("size", "1000"))
				.andExpect(status().isOk())
				.andReturn();
		Page<?> reviewPage = (Page<?>) result.getModelAndView().getModel().get("reviewPage");
		assertThat(reviewPage.getSize()).isEqualTo(100);
	}

	@Test
	void listPagingFixed() throws Exception {
		mvc.perform(get("/review/list").param("page", "0"))
				.andExpect(status().isOk());
		mvc.perform(get("/review/list").param("size", "0"))
				.andExpect(status().isOk());
	}

	private ResultActions postModify(Long reviewId, MemberContext memberContext, String score, String content) throws Exception {
		return mvc.perform(post("/review/" + reviewId + "/modify")
				.with(user(memberContext))
				.with(csrf())
				.param("gameId", "999999")
				.param("score", score)
				.param("content", content));
	}

	private void assertUnchanged(Long reviewId) {
		Review review = reviewService.findById(reviewId);
		assertThat(review.getContent()).isEqualTo("리뷰 내용");
		assertThat(review.getScore()).isEqualTo(5);
	}

	private void expectModifyError(Long reviewId, String score, String content) throws Exception {
		postModify(reviewId, writerContext, score, content)
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", startsWith("/review/" + reviewId + "/modify?errorMsg=")));

		assertUnchanged(reviewId);
	}

	@Test
	void writerModifies() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		postModify(reviewId, writerContext, "3", "수정한\r\n내용")
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/" + reviewId));

		Review review = reviewService.findById(reviewId);
		assertThat(review.getContent()).isEqualTo("수정한\n내용");
		assertThat(review.getScore()).isEqualTo(3);
		assertThat(review.getGameId()).isEqualTo(game.getId());
		assertThat(review.getUserId()).isEqualTo(writerContext.getId());
	}

	@Test
	void modifyForm() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(get("/review/" + reviewId + "/modify").with(user(writerContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("action=\"/review/" + reviewId + "/modify\"")))
				.andExpect(content().string(containsString(">리뷰 내용</textarea>")))
				.andExpect(content().string(containsString("value=\"5\"")));
	}

	@Test
	void modifyShowsError() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(get("/review/" + reviewId + "/modify")
						.with(user(writerContext))
						.param("errorMsg", "리뷰 내용을 입력해주세요."))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("리뷰 내용을 입력해주세요.")));
	}

	@Test
	void otherModifyDenied() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(get("/review/" + reviewId + "/modify").with(user(otherContext)))
				.andExpect(status().isForbidden());
		postModify(reviewId, otherContext, "3", "수정한 내용")
				.andExpect(status().isForbidden());

		assertUnchanged(reviewId);
	}

	@Test
	void adminModifyDenied() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(get("/review/" + reviewId + "/modify").with(user(adminContext)))
				.andExpect(status().isForbidden());
		postModify(reviewId, adminContext, "3", "수정한 내용")
				.andExpect(status().isForbidden());

		assertUnchanged(reviewId);
	}

	@Test
	void anonymousModify() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		mvc.perform(get("/review/" + reviewId + "/modify"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrlPattern("**/member/login"));
		mvc.perform(post("/review/" + reviewId + "/modify")
						.with(csrf())
						.param("score", "3")
						.param("content", "수정한 내용"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrlPattern("**/member/login"));

		assertUnchanged(reviewId);
	}

	@Test
	void modifyNotFound() throws Exception {
		mvc.perform(get("/review/999999/modify").with(user(writerContext)))
				.andExpect(status().isNotFound());
		postModify(999999L, writerContext, "3", "수정한 내용")
				.andExpect(status().isNotFound());
	}

	@Test
	void modifyInvalid() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		expectModifyError(reviewId, "0", "수정한 내용");
		expectModifyError(reviewId, "6", "수정한 내용");
		expectModifyError(reviewId, "3", "");
		expectModifyError(reviewId, "3", "   ");
		expectModifyError(reviewId, "3", "가".repeat(1001));
	}

	@Test
	void modifyCrlfMaxLength() throws Exception {
		Long reviewId = writeReview(writerContext.getId());

		postModify(reviewId, writerContext, "3", "가".repeat(499) + "\r\n" + "가".repeat(500))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/" + reviewId));

		assertThat(reviewService.findById(reviewId).getContent())
				.isEqualTo("가".repeat(499) + "\n" + "가".repeat(500));
	}

	@Test
	void modifyButtonVisibility() throws Exception {
		Long reviewId = writeReview(writerContext.getId());
		String href = "href=\"/review/" + reviewId + "/modify\"";

		mvc.perform(get("/review/" + reviewId).with(user(writerContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(href)));

		mvc.perform(get("/review/" + reviewId).with(user(adminContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString(href))));

		mvc.perform(get("/review/" + reviewId).with(user(otherContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString(href))));

		mvc.perform(get("/review/" + reviewId))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString(href))));
	}
}
