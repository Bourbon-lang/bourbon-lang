load("@rules_java//java:defs.bzl", "java_test")

def _test_target_name(src):
    name = src.removesuffix(".disabled").removesuffix(".bourbon.txt")
    return name

def bourbon_test_suite(
        name,
        srcs,
        data = [],
        args = [],
        jvm_flags = [],
        runtime_deps = [],
        visibility = None,
        **kwargs):
    test_targets = []
    pkg = native.package_name()

    for src in srcs:
        target_name = _test_target_name(src)
        file_path = "%s/%s" % (pkg, src) if pkg else src

        java_test(
            name = target_name,
            args = [
                "--select-file",
                file_path,
            ] + args,
            data = [src] + data,
            jvm_flags = jvm_flags,
            main_class = "org.bourbon.compiler.testengine.BourbonTestLauncher",
            use_testrunner = False,
            visibility = ["//visibility:private"],
            runtime_deps = [
                "//compiler/test-engine:test_engine",
                "@maven//:org_junit_platform_junit_platform_console",
                "@maven//:org_junit_platform_junit_platform_launcher",
            ] + runtime_deps,
            **kwargs
        )
        test_targets.append(":" + target_name)

    native.test_suite(
        name = name,
        tests = test_targets,
        visibility = visibility,
    )
