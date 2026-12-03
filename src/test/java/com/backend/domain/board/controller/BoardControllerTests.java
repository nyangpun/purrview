package com.backend.domain.board.controller;

import com.backend.domain.board.entity.Board;
import com.backend.domain.board.service.BoardService;
import com.backend.domain.member.entity.Member;
import com.backend.domain.member.service.MemberService;
import com.backend.global.security.dto.MemberContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BoardControllerTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private BoardService boardService;

	private MemberContext adminContext;
	private MemberContext userContext;

	@BeforeEach
	void setUp() {
		Member admin = memberService.join("boardadmin", "1234", "boardadmin@example.com");
		adminContext = new MemberContext(admin, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

		Member member = memberService.join("boarduser", "1234", "boarduser@example.com");
		userContext = new MemberContext(member, List.of(new SimpleGrantedAuthority("ROLE_USER")));
	}

	private ResultActions postNew(MemberContext memberContext, String gameId, String title) throws Exception {
		return mvc.perform(post("/board/new")
				.with(user(memberContext))
				.with(csrf())
				.param("gameId", gameId)
				.param("title", title));
	}

	private void expectNewError(String gameId, String title) throws Exception {
		int before = boardService.findAll().size();

		postNew(adminContext, gameId, title)
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", startsWith("/board/new?errorMsg=")));

		assertThat(boardService.findAll()).hasSize(before);
	}

	@Test
	void emptyGameId() throws Exception {
		expectNewError("", "게시판");
	}

	@Test
	void emptyTitle() throws Exception {
		expectNewError("990101", "");
		expectNewError("990101", "   ");
	}

	@Test
	void titleTooLong() throws Exception {
		expectNewError("990101", "가".repeat(256));
	}

	@Test
	void titleMaxLength() throws Exception {
		postNew(adminContext, "990101", "가".repeat(255))
				.andExpect(status().is3xxRedirection());

		assertThat(boardService.existsByGameId(990101L)).isTrue();
	}

	@Test
	void duplicateGameId() throws Exception {
		Board board = boardService.create(990102L, "기존 게시판");

		expectNewError("990102", "새 게시판");

		assertThat(boardService.findById(board.getId()).getTitle()).isEqualTo("기존 게시판");
	}

	@Test
	void createSuccess() throws Exception {
		postNew(adminContext, "990103", "새 게시판")
				.andExpect(status().is3xxRedirection());

		assertThat(boardService.existsByGameId(990103L)).isTrue();
	}

	@Test
	void userDenied() throws Exception {
		postNew(userContext, "990104", "")
				.andExpect(status().isForbidden());

		assertThat(boardService.existsByGameId(990104L)).isFalse();
	}

	@Test
	void newShowsError() throws Exception {
		mvc.perform(get("/board/new")
						.with(user(adminContext))
						.param("errorMsg", "이미 게시판이 있는 게임입니다."))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("이미 게시판이 있는 게임입니다.")))
				.andExpect(content().string(containsString("maxlength=\"255\"")));
	}

	@Test
	void detailNotFound() throws Exception {
		mvc.perform(get("/board/999999"))
				.andExpect(status().isNotFound());
	}
}
