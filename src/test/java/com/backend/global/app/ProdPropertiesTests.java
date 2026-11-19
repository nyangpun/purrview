package com.backend.global.app;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// prod 프로필은 Postgres·환경변수가 필요해 컨텍스트를 띄울 수 없으므로 yml만 읽어서 확인한다.
class ProdPropertiesTests {

	private StandardEnvironment env;

	@BeforeEach
	void setUp() throws IOException {
		List<PropertySource<?>> prod = new YamlPropertySourceLoader()
				.load("prod", new ClassPathResource("application-prod.yml"));

		env = new StandardEnvironment();
		MutablePropertySources sources = env.getPropertySources();
		sources.addFirst(new MapPropertySource("fakeEnv", Map.of(
				"CUSTOM_SITE_BACKURL", "https://a.example.com"
		)));
		prod.forEach(sources::addLast);
	}

	@Test
	void oauthRedirectUriUsesBackUrl() {
		assertThat(env.getProperty("spring.security.oauth2.client.registration.kakao.redirect-uri"))
				.isEqualTo("https://a.example.com/login/oauth2/code/kakao");
		assertThat(env.getProperty("spring.security.oauth2.client.registration.google.redirect-uri"))
				.isEqualTo("https://a.example.com/login/oauth2/code/google");
	}

	@Test
	void sessionCookieIsSecureAndLax() {
		assertThat(env.getProperty("server.servlet.session.cookie.secure")).isEqualTo("true");
		assertThat(env.getProperty("server.servlet.session.cookie.same-site")).isEqualTo("lax");
	}

	@Test
	void forwardHeadersStrategyIsNative() {
		assertThat(env.getProperty("server.forward-headers-strategy")).isEqualTo("native");
	}
}
