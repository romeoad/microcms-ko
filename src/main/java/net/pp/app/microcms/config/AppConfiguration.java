package net.pp.app.microcms.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.ext.javatime.deser.LocalDateDeserializer;
import tools.jackson.databind.module.SimpleModule;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.util.Locale;

@Configuration(proxyBeanMethods = false)
public class AppConfiguration {
  private static final DateTimeFormatter YEAR_WITH_ERA = new DateTimeFormatterBuilder()
      .parseCaseInsensitive()
      .appendPattern("y G")
      .parseDefaulting(ChronoField.MONTH_OF_YEAR, 1)
      .parseDefaulting(ChronoField.DAY_OF_MONTH, 1)
      .toFormatter(Locale.ENGLISH)
      .withResolverStyle(ResolverStyle.STRICT);

  @Bean
  JacksonModule localDateModule() {
    var eraDateDeserializer = new LocalDateDeserializer(YEAR_WITH_ERA);
    var dateDeserializer = new StdDeserializer<LocalDate>(LocalDate.class) {
      @Override
      public LocalDate deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.hasToken(JsonToken.VALUE_STRING) && parser.getString().strip().contains(" ")) {
          return eraDateDeserializer.deserialize(parser, context);
        }
        return LocalDateDeserializer.INSTANCE.deserialize(parser, context);
      }
    };
    return new SimpleModule().addDeserializer(LocalDate.class, dateDeserializer);
  }
}
