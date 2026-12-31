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

run kubectl apply -f https://raw.githubusercontent.com/kubernetes/ingress-nginx/main/deploy/static/provider/kind/deploy.yaml

run kubectl wait --namespace ingress-nginx --for=condition=ready pod --selector=app.kubernetes.io/component=controller --timeout=120s

run kubectl apply -f "./k8s/ingress.yml"

kubectl port-forward service/ingress-nginx-controller -n ingress-nginx 6969:80 --address=127.0.0.1
