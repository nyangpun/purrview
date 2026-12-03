package com.backend.global.security;

import com.backend.domain.game.entity.Game;
import com.backend.domain.game.repository.GameRepository;
import com.backend.domain.member.entity.Member;
import com.backend.domain.member.service.MemberService;
import com.backend.global.security.dto.MemberContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CsrfTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private GameRepository gameRepository;

	private MemberContext memberContext;

	@BeforeEach
	void setUp() {
		Member member = memberService.join("csrf", "1234", "csrf@example.com");
		List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_USER"));
		memberContext = new MemberContext(member, authorities);
	}

	@Test
	void postWithoutTokenIsForbidden() throws Exception {
		mvc.perform(post("/review/write")
						.with(user(memberContext))
						.param("gameId", "1")
						.param("score", "5")
						.param("content", "내용"))
				.andExpect(status().isForbidden());
	}

	@Test
	void postWithTokenIsNotBlocked() throws Exception {
		Game game = gameRepository.save(Game.builder().appid(990002).name("csrf 테스트 게임").build());

		mvc.perform(post("/review/write")
						.with(user(memberContext))
						.with(csrf())
						.param("gameId", String.valueOf(game.getId()))
						.param("score", "5")
						.param("content", "내용"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/review/game/" + game.getId()));
	}

	@Test
	void joinFormHasToken() throws Exception {
		mvc.perform(get("/member/join"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("name=\"_csrf\"")));
	}

	@Test
	void loginFormHasToken() throws Exception {
		mvc.perform(get("/member/login"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("name=\"_csrf\"")));
	}

	@Test
	void modifyFormHasToken() throws Exception {
		mvc.perform(get("/member/modify").with(user(memberContext)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("name=\"_csrf\"")));
	}

	@Test
	void multipartWithoutTokenIsForbidden() throws Exception {
		mvc.perform(multipart("/member/join")
						.param("email", "csrf@example.com")
						.param("password", "1234"))
				.andExpect(status().isForbidden());

		mvc.perform(multipart("/member/modify")
						.with(user(memberContext))
						.param("username", "changed"))
				.andExpect(status().isForbidden());
	}

	@Test
	void multipartWithTokenIsNotBlocked() throws Exception {
		mvc.perform(multipart("/member/modify")
						.with(user(memberContext))
						.with(csrf())
						.param("username", "changed"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/member/profile"));
	}

	@Test
	void logoutWithPost() throws Exception {
		mvc.perform(post("/member/logout")
						.with(user(memberContext))
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/"))
				.andExpect(unauthenticated());
	}

	@Test
	void logoutWithGetDoesNotLogout() throws Exception {
		mvc.perform(get("/member/logout").with(user(memberContext)))
				.andExpect(status().isNotFound())
				.andExpect(authenticated());
	}
}
