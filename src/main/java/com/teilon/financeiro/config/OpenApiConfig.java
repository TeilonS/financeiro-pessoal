package com.teilon.financeiro.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(title = "Minhas Finanças API", version = "1.0"))
@SecurityScheme(
        name = "cookieAuth",
        type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.COOKIE,
        paramName = "auth_token",
        description = """
                A autenticação é por cookie httpOnly. Para testar por aqui, chame
                POST /auth/login nesta mesma página: o cookie auth_token é gravado
                pelo navegador e vai sozinho nas chamadas seguintes. O botão
                Authorize não é necessário — e não funcionaria, porque o cookie é
                httpOnly e o JavaScript da página não o enxerga.

                Fora do navegador (curl, Hoppscotch), o filtro também aceita o
                cabeçalho Authorization: Bearer <token>; pegue o valor do cookie
                devolvido pelo login.
                """
)
public class OpenApiConfig {}
