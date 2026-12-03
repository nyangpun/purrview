package com.backend.global.security;

import com.backend.domain.member.entity.Member;
import com.backend.domain.member.repository.MemberRepository;
import com.backend.domain.member.service.MemberService;
import com.backend.global.security.dto.MemberContext;
import com.backend.global.security.exception.OAuthLoginRejectedException;
import com.backend.global.security.service.OAuth2UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.web.WebAttributes;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestOperations;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OAuth2LoginTests {

	private static final long KAKAO_ID = 123456789L;
	private static final String KAKAO_FALLBACK_EMAIL = KAKAO_ID + "@kakao.com";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private ClientRegistrationRepository clientRegistrationRepository;

	private OAuth2UserService oAuth2UserService;

	@BeforeEach
	void setUp() {
		oAuth2UserService = new OAuth2UserService(memberRepository);
	}

	// 제공자 사용자 정보 요청은 mock으로 대신하고, 요청이 실제로 나갔는지 확인한다
	private MemberContext loadUser(String registrationId, Map<String, Object> attributes) {
		RestOperations restOperations = mock(RestOperations.class);
		oAuth2UserService.setRestOperations(restOperations);
		doReturn(ResponseEntity.ok(attributes))
				.when(restOperations).exchange(any(RequestEntity.class), any(ParameterizedTypeReference.class));

		OAuth2AccessToken accessToken = new OAuth2AccessToken(
				OAuth2AccessToken.TokenType.BEARER, "token", Instant.now(), Instant.now().plusSeconds(60));
		OAuth2UserRequest request = new OAuth2UserRequest(
				clientRegistrationRepository.findByRegistrationId(registrationId), accessToken);

		try {
			return (MemberContext) oAuth2UserService.loadUser(request);
		} finally {
			verify(restOperations).exchange(any(RequestEntity.class), any(ParameterizedTypeReference.class));
		}
	}

	private Map<String, Object> kakaoAttributes(String email, Boolean valid, Boolean verified) {
		Map<String, Object> kakaoAccount = new HashMap<>();
		kakaoAccount.put("has_email", email != null);
		if (email != null) {
			kakaoAccount.put("email", email);
		}
		if (valid != null) {
			kakaoAccount.put("is_email_valid", valid);
		}
		if (verified != null) {
			kakaoAccount.put("is_email_verified", verified);
		}

		Map<String, Object> attributes = new HashMap<>();
		attributes.put("id", KAKAO_ID);
		attributes.put("kakao_account", kakaoAccount);
		return attributes;
	}

	private Map<String, Object> googleAttributes(String email, Object verified) {
		Map<String, Object> attributes = new HashMap<>();
		attributes.put("sub", "google-sub");
		attributes.put("email", email);
		if (verified != null) {
			attributes.put("email_verified", verified);
		}
		return attributes;
	}

	private void expectRejected(String registrationId, Map<String, Object> attributes) {
		assertThatThrownBy(() -> loadUser(registrationId, attributes))
				.isInstanceOf(OAuthLoginRejectedException.class);
	}

	@Test
	void kakaoVerifiedEmailJoinsNewMember() {
		MemberContext context = loadUser("kakao", kakaoAttributes("kakaonew@example.com", true, true));

		Member member = memberRepository.findByEmail("kakaonew@example.com").orElseThrow();
		assertThat(context.getId()).isEqualTo(member.getId());
		assertThat(member.getUsername()).isEqualTo("KAKAO_" + KAKAO_ID);
		assertThat(member.getPassword()).isEmpty();
		assertThat(member.isEmailVerified()).isTrue();
	}

	@Test
	void kakaoVerifiedEmailLogsInAgain() {
		Member member = memberService.join("KAKAO_" + KAKAO_ID, "", "kakaoagain@example.com");
		long count = memberRepository.count();

		MemberContext context = loadUser("kakao", kakaoAttributes("kakaoagain@example.com", true, true));

		assertThat(context.getId()).isEqualTo(member.getId());
		assertThat(memberRepository.count()).isEqualTo(count);
	}

	@Test
	void kakaoVerifiedEmailLogsInToPasswordMemberWithoutChangingIt() {
		Member member = memberService.join("kakaopw", "encoded", "kakaopw@example.com");
		member.setEmailVerified(false);

		MemberContext context = loadUser("kakao", kakaoAttributes("kakaopw@example.com", true, true));

		assertThat(context.getId()).isEqualTo(member.getId());
		Member saved = memberRepository.findByEmail("kakaopw@example.com").orElseThrow();
		assertThat(saved.getPassword()).isEqualTo("encoded");
		assertThat(saved.isEmailVerified()).isFalse();
	}

	@Test
	void kakaoUnverifiedEmailIsRejected() {
		long count = memberRepository.count();

		expectRejected("kakao", kakaoAttributes("kakaobad@example.com", true, false));
		expectRejected("kakao", kakaoAttributes("kakaobad@example.com", false, true));
		expectRejected("kakao", kakaoAttributes("kakaobad@example.com", null, true));
		expectRejected("kakao", kakaoAttributes("kakaobad@example.com", true, null));

		assertThat(memberRepository.count()).isEqualTo(count);
	}

	@Test
	void kakaoUnverifiedEmailDoesNotLogInToExistingMember() {
		memberService.join("kakaovictim", "encoded", "kakaovictim@example.com");

		expectRejected("kakao", kakaoAttributes("kakaovictim@example.com", true, false));

		Member saved = memberRepository.findByEmail("kakaovictim@example.com").orElseThrow();
		assertThat(saved.getPassword()).isEqualTo("encoded");
		assertThat(saved.isEmailVerified()).isTrue();
	}

	@Test
	void kakaoWithoutEmailJoinsWithFallbackEmail() {
		MemberContext context = loadUser("kakao", kakaoAttributes(null, null, null));

		Member member = memberRepository.findByEmail(KAKAO_FALLBACK_EMAIL).orElseThrow();
		assertThat(context.getId()).isEqualTo(member.getId());
		assertThat(member.getPassword()).isEmpty();
	}

	@Test
	void kakaoWithoutEmailLogsInAgain() {
		Member member = memberService.join("KAKAO_" + KAKAO_ID, "", KAKAO_FALLBACK_EMAIL);

		MemberContext context = loadUser("kakao", kakaoAttributes(null, null, null));

		assertThat(context.getId()).isEqualTo(member.getId());
	}

	@Test
	void kakaoWithoutEmailIsRejectedForPasswordMember() {
		memberService.join("kakaofallback", "encoded", KAKAO_FALLBACK_EMAIL);

		expectRejected("kakao", kakaoAttributes(null, null, null));

		Member saved = memberRepository.findByEmail(KAKAO_FALLBACK_EMAIL).orElseThrow();
		assertThat(saved.getPassword()).isEqualTo("encoded");
	}

	@Test
	void googleVerifiedEmailJoinsNewMember() {
		MemberContext context = loadUser("google", googleAttributes("googlenew@example.com", true));

		Member member = memberRepository.findByEmail("googlenew@example.com").orElseThrow();
		assertThat(context.getId()).isEqualTo(member.getId());
		assertThat(member.getUsername()).isEqualTo("GOOGLE_google-sub");
		assertThat(member.getPassword()).isEmpty();
		assertThat(member.isEmailVerified()).isTrue();
	}

	@Test
	void googleVerifiedEmailLogsInAgain() {
		Member member = memberService.join("GOOGLE_google-sub", "", "googleagain@example.com");
		long count = memberRepository.count();

		MemberContext context = loadUser("google", googleAttributes("googleagain@example.com", true));

		assertThat(context.getId()).isEqualTo(member.getId());
		assertThat(memberRepository.count()).isEqualTo(count);
	}

	@Test
	void googleUnverifiedEmailIsRejected() {
		memberService.join("googlevictim", "encoded", "googlevictim@example.com");
		long count = memberRepository.count();

		expectRejected("google", googleAttributes("googlevictim@example.com", false));
		expectRejected("google", googleAttributes("googlevictim@example.com", null));
		expectRejected("google", googleAttributes("googlenew2@example.com", false));

		assertThat(memberRepository.count()).isEqualTo(count);
		Member saved = memberRepository.findByEmail("googlevictim@example.com").orElseThrow();
		assertThat(saved.getPassword()).isEqualTo("encoded");
		assertThat(saved.isEmailVerified()).isTrue();
	}

	@Test
	void oauthFailureRedirectsToLoginFail() throws Exception {
		mvc.perform(get("/login/oauth2/code/kakao").param("code", "code").param("state", "state"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/member/loginfail"));
	}

	@Test
	void formLoginFailureStillRedirectsToLoginFail() throws Exception {
		mvc.perform(post("/member/login")
						.with(csrf())
						.param("email", "nobody@example.com")
						.param("password", "wrong"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/member/loginfail"));
	}

	// Thymeleaf JS 인라이닝은 비 ASCII 문자를 유니코드 이스케이프로 출력한다
	private String jsEscaped(String text) {
		StringBuilder sb = new StringBuilder();
		for (char c : text.toCharArray()) {
			sb.append(c < 128 ? String.valueOf(c) : "\\u%04X".formatted((int) c));
		}
		return sb.toString();
	}

	private String loginFailPage(Exception exception) throws Exception {
		return mvc.perform(get("/member/loginfail").sessionAttr(WebAttributes.AUTHENTICATION_EXCEPTION, exception))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
	}

	@Test
	void loginFailShowsRejectedReason() throws Exception {
		String message = "카카오 계정의 이메일이 인증되지 않았습니다.";

		assertThat(loginFailPage(new OAuthLoginRejectedException(message))).contains(jsEscaped(message));
	}

	@Test
	void loginFailShowsSocialLoginFailure() throws Exception {
		String page = loginFailPage(new OAuth2AuthenticationException(new OAuth2Error("access_denied")));

		assertThat(page).contains(jsEscaped("소셜 로그인에 실패했습니다. 다시 시도해주세요."));
		assertThat(page).doesNotContain(jsEscaped("이메일과 비밀번호를 확인해 주세요."));
	}

	@Test
	void loginFailKeepsFormLoginMessage() throws Exception {
		mvc.perform(get("/member/loginfail").sessionAttr(WebAttributes.AUTHENTICATION_EXCEPTION, new BadCredentialsException("bad")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(jsEscaped("이메일과 비밀번호를 확인해 주세요."))))
				.andExpect(content().string(not(containsString(jsEscaped("소셜 로그인")))));
	}
}
