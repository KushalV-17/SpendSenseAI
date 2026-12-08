package com.spendsense.backend.config;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LocalAccessConfigTest {
 @Test void onlyNumericLoopbackCanStartLocalOwnerMode(){for(String host:new String[]{"0.0.0.0","::","192.168.1.2","localhost",""})assertThrows(IllegalStateException.class,()->new LocalAccessConfig(host));for(String host:new String[]{"127.0.0.1","::1","[::1]"})assertDoesNotThrow(()->new LocalAccessConfig(host));}
}
