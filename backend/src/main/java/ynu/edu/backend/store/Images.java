package ynu.edu.backend.store;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.core.io.FileSystemResource;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class Images {
  private final Path root = Path.of("data", "images");

  @PostMapping("/staff/images")
  public Map<String, String> upload(@RequestParam("file") MultipartFile file) throws IOException {
    Files.createDirectories(root);
    String name = UUID.randomUUID() + ".png";
    try (var stream = ImageIO.createImageInputStream(file.getInputStream())) {
      var readers = ImageIO.getImageReaders(stream);
      if (!readers.hasNext()) throw new IllegalArgumentException("请选择 PNG 或 JPEG 图片");
      var reader = readers.next();
      try {
        reader.setInput(stream);
        if (!Set.of("png", "jpeg").contains(reader.getFormatName().toLowerCase(Locale.ROOT))
            || reader.getWidth(0) > 3000
            || reader.getHeight(0) > 3000)
          throw new IllegalArgumentException("仅支持宽高不超过 3000 像素的 PNG 或 JPEG");
        ImageIO.write(reader.read(0), "png", root.resolve(name).toFile());
      } finally {
        reader.dispose();
      }
    }
    return Map.of("image", name);
  }

  @GetMapping(value = "/images/{name}", produces = "image/png")
  public FileSystemResource read(@PathVariable String name) {
    if (!name.matches("[a-f0-9-]{36}\\.png") || !Files.isRegularFile(root.resolve(name)))
      throw new IllegalArgumentException("图片不存在");
    return new FileSystemResource(root.resolve(name));
  }
}
