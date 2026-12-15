package com.campusflow.common.storage;

import com.campusflow.common.CampusFlowProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

@Configuration
public class StorageConfig {
    @Bean
    ObjectStorage objectStorage(CampusFlowProperties props) {
        var s = props.storage();
        if ("s3".equalsIgnoreCase(s.type())) {
            return new S3ObjectStorage(s.s3Endpoint(), s.s3Region(), s.s3Bucket(), s.s3AccessKey(), s.s3SecretKey());
        }
        return new LocalObjectStorage(Path.of(s.localDir()));
    }
}
