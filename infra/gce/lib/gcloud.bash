# Shared by provision.sh and may-read.sh: "it is not there" is told apart from "that could not be
# checked" (M24). Sourced, after config.bash.

require_gcloud() {
  type -P gcloud >/dev/null || fail "gcloud is not installed, or not in PATH"
}

# says_missing <error> <gcloud describe command...>: whether gcloud's error says that this very
# resource does not exist. Anything else, such as an expired login, says nothing about it.
says_missing() {
  local error="$1" name
  shift
  name="$*"
  name="${name#* describe }"
  name="${name%% *}"
  if [ "$1 $2" = "storage objects" ]; then
    # gcloud shows the slashes in an object's name as %2F.
    local object="${name#gs://*/}"
    name="${name%"$object"}${object//\//%2F}"
  fi
  case "$1 $2" in
    "compute "*) [[ "$error" == *"Could not fetch resource"*"/$name' was not found"* ]] ;;
    "secrets "*) [[ "$error" == *"NOT_FOUND: Secret ["*"/secrets/$name] not found"* ]] ;;
    "storage "*) [[ "$error" == *"$name not found: 404"* ]] ;;
    "iam service-accounts") [[ "$error" == *"NOT_FOUND: Unknown service account"* ]] ;;
    "iam workload-identity-pools") [[ "$error" == *"NOT_FOUND: Requested entity was not found"* ]] ;;
    *) false ;;
  esac
}

secret_of() {
  echo "chessgame-$1-database-url"
}
