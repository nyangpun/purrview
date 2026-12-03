package com.backend.domain.game.controller;

import com.backend.domain.game.service.GameService;
import com.backend.domain.member.entity.Member;
import com.backend.domain.member.service.MemberService;
import com.backend.global.security.dto.MemberContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class GameControllerTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MemberService memberService;

	@MockitoBean
	private GameService gameService;

	private MemberContext adminContext;
	private MemberContext userContext;

	@BeforeEach
	void setUp() {
		Member admin = memberService.join("gameadmin", "1234", "gameadmin@example.com");
		adminContext = new MemberContext(admin, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

		Member member = memberService.join("gameuser", "1234", "gameuser@example.com");
		userContext = new MemberContext(member, List.of(new SimpleGrantedAuthority("ROLE_USER")));
	}

	private void verifyCalled(String path) {
		if (path.equals("/game/sync")) {
			verify(gameService).syncAllFromSteamSpy();
			verify(gameService, never()).filltags();
		} else {
			verify(gameService).filltags();
			verify(gameService, never()).syncAllFromSteamSpy();
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"/game/sync", "/game/filltags"})
	void adminPostWithTokenRedirectsHome(String path) throws Exception {
		mvc.perform(post(path)
						.with(user(adminContext))
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/"));

		verifyCalled(path);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/game/sync", "/game/filltags"})
	void adminPostWithoutTokenIsForbidden(String path) throws Exception {
		mvc.perform(post(path).with(user(adminContext)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(gameService);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/game/sync", "/game/filltags"})
	void userPostWithTokenIsForbidden(String path) throws Exception {
		mvc.perform(post(path)
						.with(user(userContext))
						.with(csrf()))
				.andExpect(status().isForbidden());

		verifyNoInteractions(gameService);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/game/sync", "/game/filltags"})
	void anonymousPostWithTokenRedirectsToLogin(String path) throws Exception {
		mvc.perform(post(path).with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrlPattern("**/member/login"));

		verifyNoInteractions(gameService);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/game/sync", "/game/filltags"})
	void adminGetIsNotAllowed(String path) throws Exception {
		mvc.perform(get(path).with(user(adminContext)))
				.andExpect(status().isMethodNotAllowed());

		verifyNoInteractions(gameService);
	}

	@Test
	void listEndpointIsRemoved() throws Exception {
		mvc.perform(get("/game/list").with(user(adminContext)))
				.andExpect(status().isNotFound());

		verifyNoInteractions(gameService);
	}

	@Test
	void headerShowsAdminButtonsOnlyToAdmin() throws Exception {
		mvc.perform(get("/member/profile").with(user(adminContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("action=\"/game/sync\"")))
				.andExpect(content().string(containsString("action=\"/game/filltags\"")));

		mvc.perform(get("/member/profile").with(user(userContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString("/game/sync"))))
				.andExpect(content().string(not(containsString("/game/filltags"))));
	}

	@ParameterizedTest
	@ValueSource(strings = {"/game/sync", "/game/filltags"})
	void adminPostSetsCompletionFlashMessage(String path) throws Exception {
		String expected = path.equals("/game/sync") ? "게임 동기화 완료" : "태그 채우기 완료";

		mvc.perform(post(path)
						.with(user(adminContext))
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/"))
				.andExpect(flash().attribute("adminJobMessage", expected));
	}

	@Test
	void headerAdminFormsRequireConfirm() throws Exception {
		mvc.perform(get("/member/profile").with(user(adminContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("onsubmit=\"return AdminJobForm__submit(this, '게임 동기화를 실행하시겠습니까?")))
				.andExpect(content().string(containsString("onsubmit=\"return AdminJobForm__submit(this, '태그 채우기를 실행하시겠습니까?")))
				.andExpect(content().string(containsString("시간이 오래 걸릴 수 있습니다.")))
				.andExpect(content().string(containsString("function AdminJobForm__submit(form, message)")));

		mvc.perform(get("/member/profile").with(user(userContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString("AdminJobForm__submit"))));
	}

	@Test
	void homeShowsCompletionFlashMessageAsAlert() throws Exception {
		mvc.perform(get("/").flashAttr("adminJobMessage", "게임 동기화 완료"))
				.andExpect(status().isOk())
				// Thymeleaf JS 인라이닝은 비 ASCII 문자를 유니코드 이스케이프로 출력한다 ("게임 동기화 완료")
				.andExpect(content().string(containsString("alert(\"\\uAC8C\\uC784 \\uB3D9\\uAE30\\uD654 \\uC644\\uB8CC\")")));

		mvc.perform(get("/"))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString("alert("))));
	}
}
