package top.egon.cola.tianshi.bodu.infrastructure.auth;

import java.security.interfaces.RSAPublicKey;
import java.util.Map;

@FunctionalInterface
public interface ZongrenJwksKeySource {

    Map<String, RSAPublicKey> loadKeys() throws Exception;
}
