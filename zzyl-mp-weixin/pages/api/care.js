"use strict";
const { request } = require("../../utils/request.js");

exports.feedback = (link, pageNum, day) => request({
  url: "/care/" + link + "/feedback",
  method: "get",
  params: day ? { pageNum, day } : { pageNum }
});

exports.week = (link, end) => request({
  url: "/care/" + link + "/week",
  method: "get",
  params: end ? { end } : {}
});
