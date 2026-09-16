#MISE description="Build and run the native compiler binary"
#MISE depends=["ide-setup"]
bazel build //:bourbon
if ($args.Count -eq 0) {
  & bazel-bin/compiler/cli/bourbon.exe repl
} else {
  & bazel-bin/compiler/cli/bourbon.exe $args
}
