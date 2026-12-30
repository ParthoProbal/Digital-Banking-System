run() {
  if "$@"; then
    echo "OK: $*"
  else
    echo "FAILED: $*"
  fi
}

create_secret() {
  kubectl create secret generic banking-secrets -n banking --from-env-file=./k8s/.env --dry-run=client -o yaml | kubectl apply -f -
}

run kind create cluster --config=./k8s/cluster.yml
run kubectl apply -f "./k8s/namespace.yml"
run create_secret

run kubectl apply -f "./k8s/persistentVolume.yml"
run kubectl apply -f "./k8s/claim.yml"

run kubectl apply -f ./k8s/statefulset.yml
run kubectl apply -f ./k8s/deployment.yml

run kubectl apply -f "./k8s/service.yml"
run kubectl port-forward -n banking service/fdp-ms-service 5500:80 9090:8080 --address=127.0.0.1
