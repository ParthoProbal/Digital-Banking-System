############# Runtime ###############
FROM nginx:alpine

WORKDIR /usr/share/nginx/html
# Nginx's default directory where static frontend files are served from

RUN rm -rf ./*
# Removes default Nginx welcome page files before copying our frontend

COPY . .
# Copies index.html, css/, and js/ into Nginx's web root (excluding files in .dockerignore)

EXPOSE 80
# Documents that the container serves HTTP traffic on port 80

CMD ["nginx", "-g", "daemon off;"]
# Starts Nginx in the foreground so the container stays running
