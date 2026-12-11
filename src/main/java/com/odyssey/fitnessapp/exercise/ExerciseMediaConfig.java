package com.odyssey.fitnessapp.exercise;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Serves the exercise library's photos ({@code media_frames}, {@code media_thumbnail}) from
 * {@code app.exercise-media.dir} at {@code /api/exercise-media/{path}}.
 *
 * <p>Public-domain pictures shared by every user (free-exercise-db), put there by
 * {@code ops/exercise-library/fetch-media.sh}, so they need no authentication — which also lets
 * the phone's image loader fetch them with plain GETs. Spring's resource handler rejects path
 * traversal and answers conditional requests (Last-Modified). Never point it at user content:
 * progress photos are only served through the authenticated {@code /api/photos} API.
 *
 * <p>A missing file is a 404; the phone then shows a placeholder instead of the animation.
 */
@Configuration
public class ExerciseMediaConfig implements WebMvcConfigurer {

    static final String URL_PREFIX = "/api/exercise-media/";

    private final Path directory;

    public ExerciseMediaConfig(@Value("${app.exercise-media.dir}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler(URL_PREFIX + "**")
                // Trailing slash required for a directory location; toUri() only adds it if the
                // directory already exists (it may be created after startup by fetch-media.sh).
                .addResourceLocations("file:" + directory + "/")
                // A path's picture only changes if the dataset is re-imported (rare): a month in
                // shared caches, then revalidated cheaply with If-Modified-Since.
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .resourceChain(true);
    }
}
