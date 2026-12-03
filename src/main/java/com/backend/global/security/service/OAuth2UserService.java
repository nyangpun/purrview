package com.backend.global.security.service;

import com.backend.domain.member.entity.Member;
import com.backend.domain.member.repository.MemberRepository;
import com.backend.domain.member.service.MemberService;
import com.backend.global.security.dto.MemberContext;
import com.backend.global.security.exception.OAuthLoginRejectedException;
import com.backend.global.security.exception.OAuthTypeMatchNotFoundException;
import com.backend.domain.member.exception.MemberNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@Slf4j
public class OAuth2UserService extends DefaultOAuth2UserService {

  private final MemberRepository memberRepository;

  @Override
  @Transactional
  public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
    OAuth2User oAuth2User = super.loadUser(userRequest);

    String userNameAttributeName = userRequest.getClientRegistration().getProviderDetails().getUserInfoEndpoint().getUserNameAttributeName();
    Map<String, Object> attributes = oAuth2User.getAttributes();

    String oauthId = oAuth2User.getName();
    String oauthType = userRequest.getClientRegistration().getRegistrationId().toUpperCase();

    switch (oauthType) {
      case "KAKAO" -> {
        return kakaologin(oauthType, oauthId, attributes, userNameAttributeName);
      }
      case "GOOGLE" -> {
        return googlelogin(String.valueOf(oauthType), String.valueOf(oauthId), attributes, userNameAttributeName);
      }
      default -> throw new OAuthTypeMatchNotFoundException();
    }
  }


  private OAuth2User kakaologin(String oauthType, String oauthId, Map attributes, String userNameAttributeName) {

    String email = "%s@kakao.com".formatted(oauthId);
    String username = "%s_%s".formatted(oauthType, oauthId);

    Map attributesKakaoAccount = (Map) attributes.get("kakao_account");
    String kakaoEmail = (String) attributesKakaoAccount.get("email");
    if (kakaoEmail != null) {
      if (!Boolean.TRUE.equals(attributesKakaoAccount.get("is_email_valid"))
              || !Boolean.TRUE.equals(attributesKakaoAccount.get("is_email_verified"))) {
        throw new OAuthLoginRejectedException("카카오 계정의 이메일이 인증되지 않았습니다. 카카오에서 이메일 인증을 완료한 뒤 다시 시도해주세요.");
      }
      email = kakaoEmail;
    }

    Member member = memberRepository.findByEmail(email).orElse(null);

    // 카카오가 이메일을 주지 않아 만든 주소이므로, 같은 주소로 비밀번호 가입된 계정에는 연결하지 않는다
    if (kakaoEmail == null && member != null && member.getPassword() != null && !member.getPassword().isEmpty()) {
      throw new OAuthLoginRejectedException("이미 같은 이메일로 가입된 계정이 있어 카카오로 로그인할 수 없습니다. 이메일과 비밀번호로 로그인해주세요.");
    }

    if (member == null) {
      member = Member.builder()
              .email(email)
              .username(username)
              .password("")
              .emailVerified(true)
              .build();

      memberRepository.save(member);
    }

    List<GrantedAuthority> authorities = new ArrayList<>();
    authorities.add(new SimpleGrantedAuthority("ROLE_" + member.getRole()));
    return new MemberContext(member, authorities, attributes, userNameAttributeName);
  }

  private OAuth2User googlelogin(String oauthType, String oauthId, Map attributes, String userNameAttributeName) {
    String email = (String) attributes.get("email");
    String username = "%s_%s".formatted(oauthType, oauthId);

    if (email != null && !Boolean.TRUE.equals(attributes.get("email_verified"))) {
      throw new OAuthLoginRejectedException("구글 계정의 이메일이 인증되지 않았습니다. 구글에서 이메일 인증을 완료한 뒤 다시 시도해주세요.");
    }

    Member member = memberRepository.findByEmail(email).orElse(null);

    if (member == null) {
      member = Member.builder()
              .email(email)
              .username(username)
              .password("")
              .emailVerified(true)
              .build();

      memberRepository.save(member);
    }

      List<GrantedAuthority> authorities = new ArrayList<>();
      authorities.add(new SimpleGrantedAuthority("ROLE_" + member.getRole()));
      return new MemberContext(member, authorities, attributes, userNameAttributeName);
  }
}
