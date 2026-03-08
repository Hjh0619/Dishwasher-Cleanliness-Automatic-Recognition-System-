package com.example.demo11;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;

@MultipartConfig
@WebServlet("/Register")
public class Register extends HttpServlet {


    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("utf-8");



        resp.setContentType("text/html; charset=utf-8");

        List<byte[]> photos = new LinkedList<>();
        Collection<Part> parts = req.getParts();
        for(Part p : parts) {
            if (p.getSubmittedFileName() == null)
                continue;
            InputStream is = p.getInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] b = new byte[1024];
            while(is.read(b)>0) {
                baos.write(b);
            }
            b = baos.toByteArray();
            photos.add(b);
        }

}}
