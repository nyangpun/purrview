package com.backend.domain.member.controller;

import com.backend.domain.member.entity.Member;
import com.backend.domain.member.service.MemberService;
import com.backend.global.security.dto.MemberContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MemberControllerTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MemberService memberService;

	@MockitoBean
	private JavaMailSender mailSender;

	private MemberContext memberContext;

	@BeforeEach
	void setUp() {
		Member member = memberService.join("membertest", "1234", "membertest@example.com");
		memberContext = new MemberContext(member, List.of(new SimpleGrantedAuthority("ROLE_USER")));

		memberService.join("othernick", "1234", "memberother@example.com");
	}

	private ResultActions postJoin(String email, String password, String passwordConfirm) throws Exception {
		MockHttpServletRequestBuilder request = post("/member/join").with(csrf());
		if (email != null) {
			request.param("email", email);
		}
		if (password != null) {
			request.param("password", password);
		}
		if (passwordConfirm != null) {
			request.param("passwordConfirm", passwordConfirm);
		}
		return mvc.perform(request);
	}

	private void expectJoinError(String email, String password, String passwordConfirm) throws Exception {
		postJoin(email, password, passwordConfirm)
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", startsWith("/member/join?errorMsg=")));

		if (email != null) {
			assertThat(memberService.getMemberByEmail(email)).isNull();
		}
		verifyNoInteractions(mailSender);
	}

	@Test
	void joinSuccess() throws Exception {
		postJoin("newmember@example.com", "1234", "1234")
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/member/joinsuccess"));

		assertThat(memberService.getMemberByEmail("newmember@example.com")).isNotNull();
		verify(mailSender).send(any(SimpleMailMessage.class));
	}

	@Test
	void joinEmptyEmail() throws Exception {
		expectJoinError(null, "1234", "1234");
		expectJoinError("", "1234", "1234");
		expectJoinError("   ", "1234", "1234");
	}

	@Test
	void joinInvalidEmail() throws Exception {
		expectJoinError("newmember", "1234", "1234");
		expectJoinError("newmember@example", "1234", "1234");
		expectJoinError("a".repeat(250) + "@b.com", "1234", "1234");
	}

	@Test
	void joinEmptyPassword() throws Exception {
		expectJoinError("newmember@example.com", null, null);
		expectJoinError("newmember@example.com", "", "");
		expectJoinError("newmember@example.com", "   ", "   ");
	}

	@Test
	void joinPasswordTooLong() throws Exception {
		expectJoinError("newmember@example.com", "a".repeat(73), "a".repeat(73));
	}

	@Test
	void joinPasswordConfirmMismatch() throws Exception {
		expectJoinError("newmember@example.com", "1234", "12345");
		expectJoinError("newmember@example.com", "1234", null);
	}

	@Test
	void joinDuplicateEmail() throws Exception {
		postJoin("membertest@example.com", "1234", "1234")
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/member/joinOldmember"));

		verifyNoInteractions(mailSender);
	}

	@Test
	void joinEmailUsedAsUsername() throws Exception {
		memberService.join("taken@example.com", "1234", "nicktaken@example.com");

		expectJoinError("taken@example.com", "1234", "1234");
	}

	@Test
	void layoutDoesNotReferenceMissingStaticFiles() throws Exception {
		mvc.perform(get("/member/login"))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString("/css/style.css"))))
				.andExpect(content().string(not(containsString("/js/main.js"))));
	}

	@Test
	void joinShowsError() throws Exception {
		mvc.perform(get("/member/join").param("errorMsg", "이메일 형식이 올바르지 않습니다."))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("이메일 형식이 올바르지 않습니다.")));
	}

	private ResultActions postModify(String username) throws Exception {
		return mvc.perform(post("/member/modify")
				.with(user(memberContext))
				.with(csrf())
				.param("username", username));
	}

	private void expectModifyError(String username) throws Exception {
		postModify(username)
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", startsWith("/member/modify?errorMsg=")));

		assertThat(memberService.getMemberById(memberContext.getId()).getUsername()).isEqualTo("membertest");
	}

	@Test
	void modifySuccess() throws Exception {
		postModify("  changed  ")
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/member/profile"));

		assertThat(memberService.getMemberById(memberContext.getId()).getUsername()).isEqualTo("changed");
	}

	@Test
	void modifySameUsername() throws Exception {
		postModify("membertest")
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/member/profile"));
	}

	@Test
	void modifyEmptyUsername() throws Exception {
		expectModifyError("");
		expectModifyError("   ");
	}

	@Test
	void modifyDuplicateUsername() throws Exception {
		expectModifyError("othernick");
	}

	@Test
	void modifyUsernameTooLong() throws Exception {
		expectModifyError("가".repeat(256));
	}

	@Test
	void modifyUsernameMaxLength() throws Exception {
		postModify("가".repeat(255))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/member/profile"));
	}

	@Test
	void modifyShowsError() throws Exception {
		mvc.perform(get("/member/modify")
						.with(user(memberContext))
						.param("errorMsg", "이미 사용 중인 닉네임입니다."))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("이미 사용 중인 닉네임입니다.")));
	}
}
