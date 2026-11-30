package com.init.kwave.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

// 헬스체크(/actuator/health) 기본 설정을 git 에 올라가는 actuator.properties 에서 읽는다.
// application.yml 은 git 에 없어서 이 파일로 기본값을 두고, 서버의 application.yml 에 같은 키가 있으면 그쪽이 우선한다.
@Configuration
@PropertySource("classpath:actuator.properties")
public class ActuatorConfig {
}
