FROM nginx:alpine
COPY zzyl-vue.conf /etc/nginx/conf.d/default.conf
COPY dist/ /usr/share/nginx/html/dist/
