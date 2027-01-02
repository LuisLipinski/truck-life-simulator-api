package com.luislipinski.trucklife.shared.rules;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CareerRulesProperties.class)
class CareerRulesConfiguration {
}
