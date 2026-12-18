export interface VrCameraState {
  yawDeg: number;
  pitchDeg: number;
  fovDeg: number;
  stereoSplit: boolean;
  mirrored: boolean;
}

export function createDefaultVrCameraState(): VrCameraState {
  return {
    yawDeg: 0,
    pitchDeg: 0,
    fovDeg: 78,
    stereoSplit: false,
    mirrored: false,
  };
}

export function clampVrCamera(state: VrCameraState): VrCameraState {
  return {
    ...state,
    yawDeg: ((state.yawDeg % 360) + 360) % 360,
    pitchDeg: Math.max(-85, Math.min(85, state.pitchDeg)),
    fovDeg: Math.max(40, Math.min(115, state.fovDeg)),
  };
}

function createPerspectiveMatrix(fovRad: number, aspect: number, near: number, far: number): Float32Array {
  const f = 1.0 / Math.tan(fovRad / 2);
  const nf = 1 / (near - far);
  return new Float32Array([
    f / aspect, 0, 0, 0,
    0, f, 0, 0,
    0, 0, (far + near) * nf, -1,
    0, 0, 2 * far * near * nf, 0,
  ]);
}

function createViewMatrix(yawDeg: number, pitchDeg: number, eyeOffsetX: number): Float32Array {
  const yaw = (yawDeg * Math.PI) / 180;
  const pitch = (pitchDeg * Math.PI) / 180;
  const cy = Math.cos(yaw);
  const sy = Math.sin(yaw);
  const cp = Math.cos(pitch);
  const sp = Math.sin(pitch);

  // R_x(pitch) * R_y(yaw) transposed for view rotation + tiny IPD shift
  return new Float32Array([
    cy, sy * sp, -sy * cp, 0,
    0, cp, sp, 0,
    sy, -cy * sp, cy * cp, 0,
    eyeOffsetX, 0, 0, 1,
  ]);
}

export function buildEquirectangularSphere(latBands = 40, lonBands = 60): {
  positions: Float32Array;
  uvs: Float32Array;
  indices: Uint16Array;
} {
  const positions: number[] = [];
  const uvs: number[] = [];
  const indices: number[] = [];

  for (let lat = 0; lat <= latBands; lat++) {
    const theta = (lat * Math.PI) / latBands;
    const sinTheta = Math.sin(theta);
    const cosTheta = Math.cos(theta);

    for (let lon = 0; lon <= lonBands; lon++) {
      const phi = (lon * 2 * Math.PI) / lonBands;
      const sinPhi = Math.sin(phi);
      const cosPhi = Math.cos(phi);

      const x = cosPhi * sinTheta;
      const y = cosTheta;
      const z = sinPhi * sinTheta;
      positions.push(x * 10, y * 10, z * 10);
      uvs.push(1 - lon / lonBands, lat / latBands);
    }
  }

  for (let lat = 0; lat < latBands; lat++) {
    for (let lon = 0; lon < lonBands; lon++) {
      const first = lat * (lonBands + 1) + lon;
      const second = first + lonBands + 1;
      // Inside-facing winding
      indices.push(first, second, first + 1);
      indices.push(second, second + 1, first + 1);
    }
  }

  return {
    positions: new Float32Array(positions),
    uvs: new Float32Array(uvs),
    indices: new Uint16Array(indices),
  };
}

/**
 * Lightweight zero-dependency WebGL equirectangular 360° VR sphere renderer.
 * Uploads frames from any HTMLVideoElement or HTMLCanvasElement in real time.
 */
export class VrSphereRenderer {
  private gl: WebGLRenderingContext | null = null;
  private program: WebGLProgram | null = null;
  private texture: WebGLTexture | null = null;
  private posBuf: WebGLBuffer | null = null;
  private uvBuf: WebGLBuffer | null = null;
  private idxBuf: WebGLBuffer | null = null;
  private indexCount = 0;
  private uProjLoc: WebGLUniformLocation | null = null;
  private uViewLoc: WebGLUniformLocation | null = null;
  private uMirrorLoc: WebGLUniformLocation | null = null;

  init(canvas: HTMLCanvasElement): boolean {
    const gl = canvas.getContext('webgl', {antialias: true, alpha: false});
    if (!gl) return false;

    const vsSource = `
      attribute vec3 aPos;
      attribute vec2 aUv;
      uniform mat4 uProj;
      uniform mat4 uView;
      varying vec2 vUv;
      void main() {
        vUv = aUv;
        gl_Position = uProj * uView * vec4(aPos, 1.0);
      }
    `;
    const fsSource = `
      precision mediump float;
      varying vec2 vUv;
      uniform sampler2D uTex;
      uniform float uMirror;
      void main() {
        vec2 uv = vUv;
        if (uMirror > 0.5) {
          uv.x = 1.0 - uv.x;
        }
        gl_FragColor = texture2D(uTex, uv);
      }
    `;

    const vs = this.compileShader(gl, gl.VERTEX_SHADER, vsSource);
    const fs = this.compileShader(gl, gl.FRAGMENT_SHADER, fsSource);
    if (!vs || !fs) return false;

    const program = gl.createProgram();
    if (!program) return false;
    gl.attachShader(program, vs);
    gl.attachShader(program, fs);
    gl.linkProgram(program);
    gl.deleteShader(vs);
    gl.deleteShader(fs);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
      gl.deleteProgram(program);
      return false;
    }

    const mesh = buildEquirectangularSphere();
    this.indexCount = mesh.indices.length;

    const posBuf = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, posBuf);
    gl.bufferData(gl.ARRAY_BUFFER, mesh.positions, gl.STATIC_DRAW);

    const uvBuf = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, uvBuf);
    gl.bufferData(gl.ARRAY_BUFFER, mesh.uvs, gl.STATIC_DRAW);

    const idxBuf = gl.createBuffer();
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, idxBuf);
    gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, mesh.indices, gl.STATIC_DRAW);

    const texture = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, texture);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);

    this.gl = gl;
    this.program = program;
    this.texture = texture;
    this.posBuf = posBuf;
    this.uvBuf = uvBuf;
    this.idxBuf = idxBuf;
    this.uProjLoc = gl.getUniformLocation(program, 'uProj');
    this.uViewLoc = gl.getUniformLocation(program, 'uView');
    this.uMirrorLoc = gl.getUniformLocation(program, 'uMirror');

    return true;
  }

  renderFrame(source: TexImageSource | null, camera: VrCameraState, width: number, height: number) {
    const gl = this.gl;
    const prog = this.program;
    if (!gl || !prog || !this.texture || width <= 0 || height <= 0) return;

    gl.useProgram(prog);

    const aPos = gl.getAttribLocation(prog, 'aPos');
    gl.bindBuffer(gl.ARRAY_BUFFER, this.posBuf);
    gl.enableVertexAttribArray(aPos);
    gl.vertexAttribPointer(aPos, 3, gl.FLOAT, false, 0, 0);

    const aUv = gl.getAttribLocation(prog, 'aUv');
    gl.bindBuffer(gl.ARRAY_BUFFER, this.uvBuf);
    gl.enableVertexAttribArray(aUv);
    gl.vertexAttribPointer(aUv, 2, gl.FLOAT, false, 0, 0);

    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.idxBuf);

    if (source) {
      gl.activeTexture(gl.TEXTURE0);
      gl.bindTexture(gl.TEXTURE_2D, this.texture);
      try {
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, source);
      } catch {
        // Ignore transient unready video frames or cross-origin texture restrictions
      }
    }

    gl.uniform1f(this.uMirrorLoc, camera.mirrored ? 1.0 : 0.0);
    gl.clearColor(0, 0, 0, 1);
    gl.clear(gl.COLOR_BUFFER_BIT);

    const clamped = clampVrCamera(camera);
    const fovRad = (clamped.fovDeg * Math.PI) / 180;

    if (clamped.stereoSplit) {
      const halfW = Math.max(1, Math.floor(width / 2));
      const proj = createPerspectiveMatrix(fovRad, halfW / height, 0.1, 100);
      gl.uniformMatrix4fv(this.uProjLoc, false, proj);

      // Left eye
      gl.viewport(0, 0, halfW, height);
      gl.uniformMatrix4fv(this.uViewLoc, false, createViewMatrix(clamped.yawDeg, clamped.pitchDeg, -0.04));
      gl.drawElements(gl.TRIANGLES, this.indexCount, gl.UNSIGNED_SHORT, 0);

      // Right eye
      gl.viewport(halfW, 0, width - halfW, height);
      gl.uniformMatrix4fv(this.uViewLoc, false, createViewMatrix(clamped.yawDeg, clamped.pitchDeg, 0.04));
      gl.drawElements(gl.TRIANGLES, this.indexCount, gl.UNSIGNED_SHORT, 0);
    } else {
      gl.viewport(0, 0, width, height);
      const proj = createPerspectiveMatrix(fovRad, width / height, 0.1, 100);
      gl.uniformMatrix4fv(this.uProjLoc, false, proj);
      gl.uniformMatrix4fv(this.uViewLoc, false, createViewMatrix(clamped.yawDeg, clamped.pitchDeg, 0));
      gl.drawElements(gl.TRIANGLES, this.indexCount, gl.UNSIGNED_SHORT, 0);
    }
  }

  dispose() {
    const gl = this.gl;
    if (!gl) return;
    if (this.texture) gl.deleteTexture(this.texture);
    if (this.posBuf) gl.deleteBuffer(this.posBuf);
    if (this.uvBuf) gl.deleteBuffer(this.uvBuf);
    if (this.idxBuf) gl.deleteBuffer(this.idxBuf);
    if (this.program) gl.deleteProgram(this.program);
    this.gl = null;
    this.program = null;
    this.texture = null;
    this.posBuf = null;
    this.uvBuf = null;
    this.idxBuf = null;
  }

  private compileShader(gl: WebGLRenderingContext, type: number, src: string): WebGLShader | null {
    const shader = gl.createShader(type);
    if (!shader) return null;
    gl.shaderSource(shader, src);
    gl.compileShader(shader);
    if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
      gl.deleteShader(shader);
      return null;
    }
    return shader;
  }
}
