package org.bourbon.compiler.effects;

import java.lang.annotation.*;

/// An informative annotation type used to indicate that an interface type declaration is intended to be used as an effect handler.
///
/// Effect handlers are supposed to be registered in effect context before executing functionality that uses the effect
@Documented
@Target({ ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface Effect {

    /// An informative annotation type used to indicate that an interface type declaration is intended to be used as an effect handler.
    @Documented
    @Target({ElementType.TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @interface Handler {}

    /// Informative annotation on method, marking a contractual promise to
    /// perform some effect as part of the functional signature.
    ///
    /// It can be used as a signature on method or annotate functional
    /// interface (implementations) with this to mark that its implementations
    /// are expected to perform listed effects.
    @Documented
    @Target({ElementType.METHOD, ElementType.TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @interface Performs {
        Class<?>[] value() default {};
    }
}
