package com.backend.global.app;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.reactive.function.client.WebClient; // WebClient 임포트

@Configuration
public class AppConfig {

  // Static 필드
  private static String siteBackUrl;
  private static String genFileDirPath;

  // ========== Setter 메서드 (Spring이 자동 주입) ==========

  @Value("${custom.site.backUrl}")
  public void setSiteBackUrl(String siteBackUrl) {
    AppConfig.siteBackUrl = siteBackUrl;
  }

  @Value("${custom.genFile.dirPath}")
  public void setGenFileDirPath(String genFileDirPath) {
    AppConfig.genFileDirPath = genFileDirPath;
  }

  // ========== Getter 메서드 ==========

  public static String getSiteBackUrl() {
    return siteBackUrl;
  }

  public static String getGenFileDirPath() {
    return genFileDirPath;
  }

  // WebClient Bean 추가 (RestClient 대신)
  @Bean
  public WebClient webClient() {
    return WebClient.builder()
            .codecs(configurer -> configurer
                    .defaultCodecs()
                    .maxInMemorySize(10 * 1024 * 1024) // 10MB
            )
            .build();
  }
}
