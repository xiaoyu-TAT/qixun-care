FROM nginx:alpine
COPY --chown=0:0 --chmod=0644 zzyl-vue.conf /etc/nginx/conf.d/default.conf
COPY --chown=0:0 dist/ /usr/share/nginx/html/dist/
# 只开放静态资源的读取和目录遍历权限，保持工作进程不可写。
RUN chmod -R u=rwX,go=rX /usr/share/nginx/html/dist
USER nginx
RUN test -r /usr/share/nginx/html/dist/index.html && test -r /etc/nginx/conf.d/default.conf
USER root
