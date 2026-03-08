package com.example.demo11;

import com.alibaba.fastjson.JSONObject;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.MatOfFloat;
import org.opencv.core.MatOfInt;
import org.opencv.core.Point;
import org.opencv.core.Rect;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;
import java.io.*;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@WebServlet("/HomeServlet")
@MultipartConfig(fileSizeThreshold = 1024 * 1024 * 10, // 10 MB
        maxFileSize = 1024 * 1024 * 50, // 50 MB
        maxRequestSize = 1024 * 1024 * 100) // 100 MB
public class HomeServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;

    static {
        // Load OpenCV library
        System.loadLibrary(Core.NATIVE_LIBRARY_NAME);
    }

    private final String UPLOAD_DIR = "C:/Users/22790/Desktop/picture/"; // 上传文件的存储目录
    // MySQL数据库连接信息
    private final String DB_URL = "jdbc:mysql://localhost:3306/image";
    private final String DB_USER = "root";
    private final String DB_PASSWORD = "123456";

    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.getRequestDispatcher("home.html").forward(request, response);
    }

    protected void doPost(HttpServletRequest request , HttpServletResponse response)
            throws ServletException, IOException {
        List<byte[]> cleanBowlImages = new ArrayList<>();
        List<byte[]> dirtyBowlImages = new ArrayList<>();

        for (Part part : request.getParts()) {
            if (part.getName().equals("cleanBowlImage")) {
                InputStream inputStream = part.getInputStream();
                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                byte[] buffer = new byte[1024];
                int length;
                while ((length = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, length);
                }
                cleanBowlImages.add(outputStream.toByteArray());
            } else if (part.getName().equals("dirtyBowlImage")) {
                InputStream inputStream = part.getInputStream();
                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                byte[] buffer = new byte[1024];
                int length;
                while ((length = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, length);
                }
                dirtyBowlImages.add(outputStream.toByteArray());
            }
        }

        if (!cleanBowlImages.isEmpty() && !dirtyBowlImages.isEmpty()) {
            String cleanFileName = UUID.randomUUID().toString() + ".jpg";
            String dirtyFileName = UUID.randomUUID().toString() + ".jpg";

            String cleanFilePath = UPLOAD_DIR + cleanFileName;
            String dirtyFilePath = UPLOAD_DIR + dirtyFileName;

            File cleanFile = new File(cleanFilePath);
            File dirtyFile = new File(dirtyFilePath);

            cleanFile.createNewFile();
            dirtyFile.createNewFile();

            FileOutputStream cleanFileOutputStream = new FileOutputStream(cleanFile);
            cleanFileOutputStream.write(cleanBowlImages.get(0));
            cleanFileOutputStream.close();

            FileOutputStream dirtyFileOutputStream = new FileOutputStream(dirtyFile);
            dirtyFileOutputStream.write(dirtyBowlImages.get(0));
            dirtyFileOutputStream.close();

            // 将图像保存到MySQL数据库中的干净和脏表格中
            saveImageToDatabase(cleanFilePath, "clean");
            saveImageToDatabase(dirtyFilePath, "dirty");

            // 进行图像处理
            Mat cleanBowlImage = Imgcodecs.imread(cleanFilePath);
            Mat dirtyBowlImage = Imgcodecs.imread(dirtyFilePath);

            // 将图像转换为灰度
            Mat cleanBowlGray = new Mat();
            Mat dirtyBowlGray = new Mat();
            Imgproc.cvtColor(cleanBowlImage, cleanBowlGray, Imgproc.COLOR_BGR2GRAY);
            Imgproc.cvtColor(dirtyBowlImage, dirtyBowlGray, Imgproc.COLOR_BGR2GRAY);

            // 在图像中检测圆形
            Mat cleanCircles = new Mat();
            Mat dirtyCircles = new Mat();
            Imgproc.HoughCircles(cleanBowlGray, cleanCircles, Imgproc.CV_HOUGH_GRADIENT, 1, 20, 100, 30, 0, 0);
            Imgproc.HoughCircles(dirtyBowlGray, dirtyCircles, Imgproc.CV_HOUGH_GRADIENT, 1, 20, 100, 30, 0, 0);

            // 比较圆形并确定碗是干净的还是脏的
            if (cleanCircles.cols() > 0 && dirtyCircles.cols() > 0) {
                double[] cleanC = cleanCircles.get(0, 0);
                double[] dirtyC = dirtyCircles.get(0, 0);

                int x1 = (int) (cleanC[0] - cleanC[2]);
                int y1 = (int) (cleanC[1] - cleanC[2]);
                int x2 = (int) (cleanC[0] + cleanC[2]);
                int y2 = (int) (cleanC[1] + cleanC[2]);

                Rect cleanRect = new Rect(new Point(x1, y1), new Point(x2, y2));
                Mat cleanROI = new Mat(cleanBowlImage, cleanRect);

                x1 = (int) (dirtyC[0] - dirtyC[2]);
                y1 = (int) (dirtyC[1] - dirtyC[2]);
                x2 = (int) (dirtyC[0] + dirtyC[2]);
                y2 = (int) (dirtyC[1] + dirtyC[2]);

                Rect dirtyRect = new Rect(new Point(x1, y1), new Point(x2, y2));
                Mat dirtyROI = new Mat(dirtyBowlImage, dirtyRect);

                // 计算灰度直方图
                Mat cleanHist = new Mat();
                Mat dirtyHist = new Mat();

                List<Mat> cleanROIs = new ArrayList<>();
                cleanROIs.add(cleanROI);

                List<Mat> dirtyROIs = new ArrayList<>();
                dirtyROIs.add(dirtyROI);

                MatOfInt histSize = new MatOfInt(256);
                MatOfFloat ranges = new MatOfFloat(0, 256);

                Imgproc.calcHist(cleanROIs, new MatOfInt(0), new Mat(), cleanHist, histSize, ranges);
                Imgproc.calcHist(dirtyROIs, new MatOfInt(0), new Mat(), dirtyHist, histSize, ranges);

                // 比较灰度直方图
                double correlation = Imgproc.compareHist(cleanHist, dirtyHist, Imgproc.HISTCMP_CORREL);

                // 根据相关性判断碗是干净的还是脏的
                if (correlation > 0.9) {
                    request.setAttribute("message", "恭喜,您的碗已经洗干净了");
                } else {
                    request.setAttribute("message", "很遗憾,您的碗并没有洗干净");
                }
            } else {
                request.setAttribute("message", "No circular region detected, please upload again");
            }

            // 构建JSON响应
            JSONObject jsonObject = new JSONObject();
            jsonObject.put("message", request.getAttribute("message"));
            jsonObject.put("cleanBowlImage", getBase64EncodedString(cleanFilePath));
            jsonObject.put("dirtyBowlImage", getBase64EncodedString(dirtyFilePath));

            // 将响应头设置为JSON格式
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");

            // 将JSON响应发送回客户端
            PrintWriter out = response.getWriter();
            out.print(jsonObject.toString());
            out.flush();
        } else {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void saveImageToDatabase(String imagePath, String tableName) {
        try {
            // 连接MySQL
            Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);

            // 准备SQL语句
            String sql = "INSERT INTO " + tableName + "(image) VALUES (?)";

            // 将图像文件读入字节数组中
            File imageFile = new File(imagePath);
            byte[] imageData = Files.readAllBytes(imageFile.toPath());

            // 创建一个PreparedStatement并设置参数
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setBytes(1, imageData);

            // 执行插入操作
            pstmt.executeUpdate();

            // 关闭连接和PreparedStatement
            pstmt.close();
            conn.close();
        } catch (SQLException | IOException e) {
            e.printStackTrace();
        }
    }

    private String getBase64EncodedString(String imagePath) {
        try {
            File imageFile = new File(imagePath);
            byte[] imageData = Files.readAllBytes(imageFile.toPath());
            return Base64.getEncoder().encodeToString(imageData);
        } catch (IOException e) {
            e.printStackTrace();
        }
        return "";
    }
}